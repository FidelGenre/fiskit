package com.invoicing.presentation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.application.port.out.AuthorityInvoicingPort;
import com.invoicing.application.port.out.AuthorityInvoicingPort.CaeResponse;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

/** A hand-made invoice from the dashboard, collected later: issue, list as overdue, remind, mark paid. */
@SpringBootTest
@AutoConfigureMockMvc
class DashboardInvoicesIT extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CredentialPort credentials;

    @MockitoBean
    private AuthorityAuthenticationPort authentication;

    @MockitoBean
    private AuthorityInvoicingPort wsfe;

    private String session;
    private String otherSession;

    @BeforeEach
    void prepare() throws Exception {
        String[] account = signUp();
        session = account[0];
        UUID tenant = UUID.fromString(account[1]);
        otherSession = signUp()[0];
        UUID credential = UUID.randomUUID();
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                        certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id, certificate_sha256,
                        valid_from, valid_until)
                    VALUES ('%s', '%s', 'TEST', '\\x00', '\\x01', '\\x00', '\\x00', '\\x00', 'k', '\\x00',
                        now(), now() + interval '1 year')
                    """.formatted(credential, tenant));
        }
        when(credentials.getActive(any(), any())).thenReturn(new DecryptedCredential(
                credential, tenant, Environment.TEST, 20999999995L, new byte[0], new byte[0], new byte[32]));
        when(credentials.cuitOf(any(), any())).thenReturn(20999999995L);
        when(authentication.getTicket(any(), any()))
                .thenReturn(new AccessTicket("T", "S", Instant.now(), Instant.now().plus(Duration.ofHours(12))));
        when(wsfe.lastAuthorized(any(), any(), anyInt(), any())).thenReturn(7L, 8L, 9L, 10L);
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenReturn(new CaeResponse(true, "76451234567890", LocalDate.now().plusDays(10), List.of(), List.of()));
    }

    @Test
    void issuesFromTheDashboardAndFollowsThePaymentUntilItIsPaid() throws Exception {
        LocalDate today = LocalDate.now();
        String due = today.minusDays(3).toString();
        String response = mvc.perform(dashboard(post("/internal/dashboard/invoices").param("environment", "test"), session)
                        .header("Idempotency-Key", "dashboard-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"invoice": {"point_of_sale": 1, "voucher_type": "invoice_c", "concept": "services",
                                  "receiver": {"document_type": "final_consumer", "name": "Juan Pérez",
                                               "email": "juan@cliente.test"},
                                  "service_period": {"from": "%s", "to": "%s", "payment_due_date": "%s"},
                                  "amounts": {"total": 8900},
                                  "items": [{"description": "Desarrollo web", "quantity": 1, "unit_price": 8900}]},
                                 "collection": {"due_date": "%s", "auto_remind": true}}
                                """.formatted(today.withDayOfMonth(1), today, today, due)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("authorized"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String id = JsonPath.read(response, "$.id");

        mvc.perform(dashboard(get("/internal/dashboard/invoices").param("environment", "test")
                        .param("collection", "overdue"), session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoices[0].id").value(id))
                .andExpect(jsonPath("$.invoices[0].receiver_name").value("Juan Pérez"))
                .andExpect(jsonPath("$.invoices[0].receiver_email").value("juan@cliente.test"))
                .andExpect(jsonPath("$.invoices[0].collection.due_date").value(due))
                .andExpect(jsonPath("$.invoices[0].collection.auto_remind").value(true));

        mvc.perform(dashboard(post("/internal/dashboard/invoices/" + id + "/remind").param("environment", "test"), session))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.email").value("juan@cliente.test"));
        // One a day
        mvc.perform(dashboard(post("/internal/dashboard/invoices/" + id + "/remind").param("environment", "test"), session))
                .andExpect(status().isBadRequest());

        // Another company cannot touch it
        mvc.perform(dashboard(post("/internal/dashboard/invoices/" + id + "/paid").param("environment", "test"), otherSession)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"paid\": true}"))
                .andExpect(status().isNotFound());

        mvc.perform(dashboard(post("/internal/dashboard/invoices/" + id + "/paid").param("environment", "test"), session)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"paid\": true}"))
                .andExpect(status().isNoContent());

        mvc.perform(dashboard(get("/internal/dashboard/invoices").param("environment", "test")
                        .param("collection", "unpaid"), session))
                .andExpect(jsonPath("$.invoices").isEmpty());
        mvc.perform(dashboard(get("/internal/dashboard/invoices").param("environment", "test")
                        .param("collection", "paid"), session))
                .andExpect(jsonPath("$.invoices[0].id").value(id))
                .andExpect(jsonPath("$.invoices[0].collection.reminders_sent").value(1))
                .andExpect(jsonPath("$.invoices[0].collection.paid_at").isNotEmpty());
    }

    @Test
    void anInvoiceIssuedElsewhereCanBeFollowedLater() throws Exception {
        String response = mvc.perform(dashboard(post("/internal/dashboard/invoices").param("environment", "test"), session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"invoice": {"point_of_sale": 1, "voucher_type": "invoice_c", "amounts": {"total": 50}}}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String id = JsonPath.read(response, "$.id");

        mvc.perform(dashboard(get("/internal/dashboard/invoices").param("environment", "test"), session))
                .andExpect(jsonPath("$.invoices[0].collection").isEmpty());

        mvc.perform(dashboard(post("/internal/dashboard/invoices/" + id + "/collection").param("environment", "test"), session)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"due_date\": null, \"auto_remind\": false}"))
                .andExpect(status().isNoContent());
        // No customer email: no reminder
        mvc.perform(dashboard(post("/internal/dashboard/invoices/" + id + "/remind").param("environment", "test"), session))
                .andExpect(status().isBadRequest());

        mvc.perform(dashboard(get("/internal/dashboard/invoices").param("environment", "test")
                        .param("collection", "unpaid"), session))
                .andExpect(jsonPath("$.invoices[0].id").value(id));
    }

    @Test
    void customersAreRememberedWithTheirLatestDetails() throws Exception {
        for (String details : List.of(
                "\"name\": \"Estudio Pérez SRL\", \"email\": \"viejo@perez.test\"",
                "\"name\": \"Estudio Pérez SRL\", \"email\": \"pagos@perez.test\", \"address\": \"Mitre 100\"")) {
            mvc.perform(dashboard(post("/internal/dashboard/invoices").param("environment", "test"), session)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"invoice": {"point_of_sale": 1, "voucher_type": "invoice_c", "amounts": {"total": 1000},
                                      "receiver": {"document_type": "cuit", "document_number": 30712345671,
                                                   "vat_condition_id": 1, %s}},
                                     "collection": {"due_date": null, "auto_remind": false}}
                                    """.formatted(details)))
                    .andExpect(status().isOk());
        }

        for (String query : List.of("pérez", "30-7123", "")) {
            mvc.perform(dashboard(get("/internal/dashboard/customers").param("environment", "test")
                            .param("q", query), session))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].document_type").value("cuit"))
                    .andExpect(jsonPath("$[0].document_number").value("30712345671"))
                    .andExpect(jsonPath("$[0].name").value("Estudio Pérez SRL"))
                    .andExpect(jsonPath("$[0].email").value("pagos@perez.test"))
                    .andExpect(jsonPath("$[0].address").value("Mitre 100"))
                    .andExpect(jsonPath("$[0].invoices").value(2))
                    .andExpect(jsonPath("$[0].unpaid").value(2))
                    .andExpect(jsonPath("$[0].unpaid_amount").value(2000.0));
        }
        mvc.perform(dashboard(get("/internal/dashboard/customers").param("environment", "test").param("q", "gómez"),
                        session))
                .andExpect(jsonPath("$").isEmpty());
        mvc.perform(dashboard(get("/internal/dashboard/customers").param("environment", "test"), otherSession))
                .andExpect(jsonPath("$").isEmpty());
    }

    /** @return the session token and the company id */
    private String[] signUp() throws Exception {
        String email = "collect-" + System.nanoTime() + "@example.com";
        String response = mvc.perform(post("/internal/auth/signup")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-Client-Ip", "10.78." + (System.nanoTime() % 250) + ".1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"company_name": "Acme", "name": "Ana", "email": "%s", "password": "a-long-password-123"}
                                """.formatted(email)))
                .andExpect(status().is2xxSuccessful())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return new String[] {JsonPath.read(response, "$.session_token"), JsonPath.read(response, "$.account.company_id")};
    }

    private static <T extends AbstractMockHttpServletRequestBuilder<?>> T dashboard(T request, String session) {
        request.header("X-Internal-Token", INTERNAL_TOKEN).header("X-Session-Token", session);
        return request;
    }
}
