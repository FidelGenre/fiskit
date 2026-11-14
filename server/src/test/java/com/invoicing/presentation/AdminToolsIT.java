package com.invoicing.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.invoicing.application.port.in.AdminToolsUseCase;
import com.invoicing.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The admin tools against a real PostgreSQL: removing companies (deleted or closed), support actions,
 * granted plans, the nightly housekeeping, and the cross-company reads under RLS.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AdminToolsIT extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AdminToolsUseCase tools;

    private String admin;

    @BeforeEach
    void startSession() throws Exception {
        String response = mvc.perform(post("/internal/admin/auth/login").header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-Client-Ip", randomIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(ADMIN_EMAIL, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        admin = JsonPath.read(response, "$.session_token");
    }

    @Test
    void aCompanyWithoutLiveVouchersIsDeletedWithEverythingItHad() throws Exception {
        String name = "Trial " + UUID.randomUUID();
        Signup signup = registerCompany(name);
        insertInvoice(signup.company(), "TEST", "AUTHORIZED", true);

        asAdmin(get("/internal/admin/companies/" + signup.company()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.company.name").value(name))
                .andExpect(jsonPath("$.removal").value("deleted"))
                .andExpect(jsonPath("$.counts.test_authorized").value(1))
                .andExpect(jsonPath("$.connections[0].environment").value("test"))
                .andExpect(jsonPath("$.invoices.length()").value(1));

        remove(signup.company(), "Another name").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("confirmation"));
        remove(signup.company(), "  " + name.toLowerCase() + " ").andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("deleted"));

        asAdmin(get("/internal/admin/companies/" + signup.company())).andExpect(status().isNotFound());
        account(signup.session()).andExpect(status().isUnauthorized());
        assertThat(count("SELECT count(*) FROM invoice_logs WHERE tenant_id = '" + signup.company() + "'")).isZero();
        assertThat(count("SELECT count(*) FROM users WHERE tenant_id = '" + signup.company() + "'")).isZero();
        // The audit log keeps who it was
        asAdmin(get("/internal/admin/activity"))
                .andExpect(jsonPath("$[0].action").value("delete_company"))
                .andExpect(jsonPath("$[0].company_name").value(name));
    }

    @Test
    void aCompanyWithLiveVouchersIsClosedAndItsVouchersKept() throws Exception {
        String name = "Live " + UUID.randomUUID();
        Signup signup = registerCompany(name);
        insertInvoice(signup.company(), "LIVE", "AUTHORIZED", false);

        asAdmin(get("/internal/admin/companies/" + signup.company()))
                .andExpect(jsonPath("$.removal").value("closed"));
        remove(signup.company(), name).andExpect(status().isOk()).andExpect(jsonPath("$.result").value("closed"));

        asAdmin(get("/internal/admin/companies/" + signup.company()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.company.status").value("closed"))
                .andExpect(jsonPath("$.connections[0].status").value("revoked"))
                .andExpect(jsonPath("$.counts.live_authorized").value(1));
        account(signup.session()).andExpect(status().isUnauthorized());
        // The email is free again: the person can sign up from scratch
        assertThat(count("SELECT count(*) FROM users WHERE email = '" + signup.email() + "'")).isZero();
        asAdmin(post("/internal/admin/companies/" + signup.company() + "/password-reset"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void supportActionsHelpTheOwnerGetIn() throws Exception {
        Signup signup = registerCompany("Support " + UUID.randomUUID());

        asAdmin(post("/internal/admin/companies/" + signup.company() + "/resend-verification"))
                .andExpect(status().isNoContent());
        asAdmin(post("/internal/admin/companies/" + signup.company() + "/password-reset"))
                .andExpect(status().isNoContent());
        asAdmin(post("/internal/admin/companies/" + signup.company() + "/mark-verified"))
                .andExpect(status().isNoContent());
        asAdmin(get("/internal/admin/companies/" + signup.company()))
                .andExpect(jsonPath("$.company.email_verified").value(true))
                .andExpect(jsonPath("$.activity[0].action").value("mark_verified"));
        asAdmin(post("/internal/admin/companies/" + signup.company() + "/resend-verification"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aGrantedPlanEndsAtItsDateAndIdleSignUpsStay() throws Exception {
        Signup granted = registerCompany("Granted " + UUID.randomUUID());
        String until = LocalDate.now().plusMonths(1).toString();
        asAdmin(post("/internal/admin/companies/" + granted.company() + "/grant")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"plan\": \"free\", \"until\": \"" + until + "\"}"))
                .andExpect(status().isBadRequest());
        asAdmin(post("/internal/admin/companies/" + granted.company() + "/grant")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"plan\": \"pro\", \"until\": \"" + until + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("pro"));
        asAdmin(get("/internal/admin/billing"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grants[?(@.company_id == '" + granted.company() + "')].plan").value("pro"));

        Signup stale = registerCompany("Stale " + UUID.randomUUID());
        Signup recent = registerCompany("Recent " + UUID.randomUUID());
        execute("UPDATE tenants SET plan_granted_until = now() - interval '1 hour' WHERE id = '" + granted.company() + "'");
        execute("UPDATE tenants SET created_at = now() - interval '40 days' WHERE id = '" + stale.company() + "'");
        execute("UPDATE users SET last_login_at = now() - interval '40 days' WHERE tenant_id = '" + stale.company() + "'");

        asAdmin(get("/internal/admin/system"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unverified_idle").isNumber())
                .andExpect(jsonPath("$.unverified_days").value(30));
        tools.endGrantedPlans();

        asAdmin(get("/internal/admin/companies/" + granted.company()))
                .andExpect(jsonPath("$.company.plan").value("free"))
                .andExpect(jsonPath("$.plan_granted_until").doesNotExist());
        // Idle sign-ups are only shown, never deleted on their own
        asAdmin(get("/internal/admin/companies/" + stale.company())).andExpect(status().isOk());
        asAdmin(get("/internal/admin/companies/" + recent.company())).andExpect(status().isOk());
    }

    @Test
    void funnelCountsEachStepOfTheSignUps() throws Exception {
        Signup signup = registerCompany("Funnel " + UUID.randomUUID());
        insertInvoice(signup.company(), "LIVE", "AUTHORIZED", false);

        asAdmin(get("/internal/admin/funnel").param("days", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(7))
                .andExpect(jsonPath("$.daily.length()").value(7))
                .andExpect(jsonPath("$.signed_up").isNumber())
                .andExpect(jsonPath("$.live_invoice").isNumber());
        String body = asAdmin(get("/internal/admin/funnel").param("days", "7"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        int signedUp = JsonPath.read(body, "$.signed_up");
        int connected = JsonPath.read(body, "$.connected");
        int live = JsonPath.read(body, "$.live_invoice");
        assertThat(signedUp).isGreaterThanOrEqualTo(connected);
        assertThat(connected).isGreaterThanOrEqualTo(live).isPositive();
    }

    private ResultActions remove(UUID company, String confirmation) throws Exception {
        return asAdmin(post("/internal/admin/companies/" + company + "/remove")
                .contentType(MediaType.APPLICATION_JSON).content("{\"confirmation\": \"" + confirmation + "\"}"));
    }

    private ResultActions asAdmin(MockHttpServletRequestBuilder payload) throws Exception {
        return mvc.perform(payload.header("X-Internal-Token", INTERNAL_TOKEN).header("X-Admin-Session-Token", admin));
    }

    private ResultActions account(String session) throws Exception {
        return mvc.perform(get("/internal/account").header("X-Internal-Token", INTERNAL_TOKEN)
                .header("X-Session-Token", session));
    }

    private Signup registerCompany(String name) throws Exception {
        String email = UUID.randomUUID() + "@acme.test";
        String response = mvc.perform(post("/internal/auth/signup").header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-Client-Ip", randomIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"company_name": "%s", "name": "Ana", "email": "%s",
                                 "password": "test-password-long"}""".formatted(name, email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return new Signup(UUID.fromString(JsonPath.read(response, "$.account.company_id")),
                JsonPath.read(response, "$.session_token"), email);
    }

    /** An invoice with its credential, inserted directly, optionally with a log entry. */
    private static void insertInvoice(UUID company, String environment, String state, boolean withLog)
            throws Exception {
        UUID credential = UUID.randomUUID();
        UUID invoice = UUID.randomUUID();
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                        certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id, certificate_sha256,
                        valid_from, valid_until)
                    VALUES ('%s', '%s', '%s', '\\x00', '\\x01', '\\x00', '\\x00', '\\x00', 'k', '\\x00',
                        now(), now() + interval '1 year')
                    """.formatted(credential, company, environment));
            statement.execute("""
                    INSERT INTO invoices (id, tenant_id, credential_id, environment, issuer_cuit_hash, request_hash,
                        status, point_of_sale, voucher_type, voucher_number, voucher_date, concept,
                        receiver_doc_type, receiver_doc_number, receiver_vat_condition_id, total_amount,
                        request_payload, cae, cae_due_date)
                    VALUES ('%s', '%s', '%s', '%s', '\\x01', '\\x00', '%s', 1, 11, 1, current_date, 1,
                        99, 0, 5, 100, '{}', '12345678901234', current_date + 10)
                    """.formatted(invoice, company, credential, environment, state));
            if (withLog) {
                statement.execute("""
                        INSERT INTO invoice_logs (tenant_id, invoice_id, event_type, new_status)
                        VALUES ('%s', '%s', 'STATUS_CHANGED', '%s')
                        """.formatted(company, invoice, state));
            }
        }
    }

    private static long count(String sql) throws Exception {
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement();
                ResultSet rs = statement.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static void execute(String sql) throws Exception {
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private record Signup(UUID company, String session, String email) {
    }
}
