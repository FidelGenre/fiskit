package com.invoicing.presentation;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.invoicing.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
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
 * Panel de admin de la plataforma contra PostgreSQL real: el admin inicial, la lectura entre
 * empresas (con RLS) y la suspensión.
 *
 * <p>Platform admin panel against a real PostgreSQL: bootstrap admin, cross-company reads under RLS,
 * and suspension.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AdminIT extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mvc;

    private String admin;

    @BeforeEach
    void startSession() throws Exception {
        String response = loginAdmin(ADMIN_EMAIL, ADMIN_PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.admin.email").value(ADMIN_EMAIL))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        admin = JsonPath.read(response, "$.session_token");
    }

    @Test
    void listsCompaniesWithTheirInvoicesDespiteRls() throws Exception {
        String name = "Busqueda " + UUID.randomUUID();
        UUID company = registerCompany(name).company();
        insertAuthorizedInvoice(company);

        asAdmin(get("/internal/admin/companies").param("q", name.substring(0, 20)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value(name))
                .andExpect(jsonPath("$[0].status").value("active"))
                .andExpect(jsonPath("$[0].owner_name").value("Ana"))
                .andExpect(jsonPath("$[0].invoices_total").value(1))
                .andExpect(jsonPath("$[0].invoices_this_month").value(1));
        asAdmin(get("/internal/admin/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companies").isNumber())
                .andExpect(jsonPath("$.invoices_this_month").isNumber());
    }

    @Test
    void adminPermissionDoesNotLeakToTheCompany() throws Exception {
        // Después de usar el panel de admin, una empresa sigue viendo solo sus facturas
        Signup other = registerCompany("Otra " + UUID.randomUUID());
        insertAuthorizedInvoice(registerCompany("Con factura " + UUID.randomUUID()).company());
        asAdmin(get("/internal/admin/companies")).andExpect(status().isOk());

        mvc.perform(get("/internal/dashboard/summary").param("environment", "live")
                        .header("X-Internal-Token", INTERNAL_TOKEN).header("X-Session-Token", other.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoices_authorized").value(0));
    }

    @Test
    void suspendingCutsAccessAndIsLoggedInActivity() throws Exception {
        Signup signup = registerCompany("Suspendida " + UUID.randomUUID());

        asAdmin(post("/internal/admin/companies/" + signup.company() + "/suspend")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("reason"));
        asAdmin(post("/internal/admin/companies/" + signup.company() + "/suspend")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"Falta de pago\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("suspended"));

        account(signup.session()).andExpect(status().isUnauthorized());

        asAdmin(get("/internal/admin/activity"))
                .andExpect(jsonPath("$[0].action").value("suspend_company"))
                .andExpect(jsonPath("$[0].company_id").value(signup.company().toString()))
                .andExpect(jsonPath("$[0].details").value("Falta de pago"))
                .andExpect(jsonPath("$[0].admin_email").value(ADMIN_EMAIL));

        asAdmin(post("/internal/admin/companies/" + signup.company() + "/reactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("active"));
        account(signup.session()).andExpect(status().isOk());
    }

    @Test
    void adminAndCompanySessionsDoNotMix() throws Exception {
        Signup signup = registerCompany("Mezcla " + UUID.randomUUID());

        // Una sesión de empresa no entra al panel de admin
        mvc.perform(get("/internal/admin/companies").header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-Session-Token", signup.session()))
                .andExpect(status().isUnauthorized());
        // Su token tampoco sirve como sesión de admin
        mvc.perform(get("/internal/admin/companies").header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-Admin-Session-Token", signup.session()))
                .andExpect(status().isUnauthorized());
        // Y una sesión de admin no entra a las rutas de una empresa
        asAdmin(get("/internal/account")).andExpect(status().isUnauthorized());
        asAdmin(get("/internal/api-keys")).andExpect(status().isUnauthorized());
        // Sin el token interno, nada
        mvc.perform(get("/internal/admin/companies").header("X-Admin-Session-Token", admin))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminLogoutInvalidatesTheSession() throws Exception {
        asAdmin(post("/internal/admin/auth/logout")).andExpect(status().isNoContent());
        asAdmin(get("/internal/admin/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordCannotLogIn() throws Exception {
        loginAdmin(ADMIN_EMAIL, "incorrecta-123").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("invalid_credentials"));
        // El alta pública no crea admins: un usuario de empresa no entra al panel
        loginAdmin("ana@acme.test", "contraseña-de-prueba").andExpect(status().isUnauthorized());
    }

    @Test
    void healthProbesRespond() throws Exception {
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    private ResultActions loginAdmin(String email, String password) throws Exception {
        return mvc.perform(post("/internal/admin/auth/login").header("X-Internal-Token", INTERNAL_TOKEN)
                .header("X-Client-Ip", randomIp())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password)));
    }

    private ResultActions asAdmin(MockHttpServletRequestBuilder payload) throws Exception {
        return mvc.perform(payload.header("X-Internal-Token", INTERNAL_TOKEN).header("X-Admin-Session-Token", admin));
    }

    private ResultActions account(String session) throws Exception {
        return mvc.perform(get("/internal/account").header("X-Internal-Token", INTERNAL_TOKEN)
                .header("X-Session-Token", session));
    }

    private Signup registerCompany(String name) throws Exception {
        String response = mvc.perform(post("/internal/auth/signup").header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-Client-Ip", randomIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"company_name": "%s", "name": "Ana", "email": "%s@acme.test",
                                 "password": "contraseña-de-prueba"}""".formatted(name, UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return new Signup(UUID.fromString(JsonPath.read(response, "$.account.company_id")),
                JsonPath.read(response, "$.session_token"));
    }

    /** Factura live autorizada de este mes, insertada directo en la base. */
    private static void insertAuthorizedInvoice(UUID company) throws Exception {
        UUID credential = UUID.randomUUID();
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                        certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id, certificate_sha256,
                        valid_from, valid_until)
                    VALUES ('%s', '%s', 'LIVE', '\\x00', '\\x01', '\\x00', '\\x00', '\\x00', 'k', '\\x00',
                        now(), now() + interval '1 year')
                    """.formatted(credential, company));
            statement.execute("""
                    INSERT INTO invoices (tenant_id, credential_id, environment, issuer_cuit_hash, request_hash,
                        status, point_of_sale, voucher_type, voucher_number, voucher_date, concept,
                        receiver_doc_type, receiver_doc_number, receiver_vat_condition_id, total_amount,
                        request_payload, cae, cae_due_date)
                    VALUES ('%s', '%s', 'LIVE', '\\x01', '\\x00', 'AUTHORIZED', 1, 11, 1, current_date, 1,
                        99, 0, 5, 100, '{}', '12345678901234', current_date + 10)
                    """.formatted(company, credential));
        }
    }

    private record Signup(UUID company, String session) {
    }
}
