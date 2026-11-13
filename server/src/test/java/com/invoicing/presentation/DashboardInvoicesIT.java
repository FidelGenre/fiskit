package com.invoicing.presentation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
        when(credentials.cuitOf(any(), any())).thenReturn(20111111112L);
        when(authentication.getTicket(any(), any()))
                .thenReturn(new AccessTicket("T", "S", Instant.now(), Instant.now().plus(Duration.ofHours(12))));
        when(wsfe.lastAuthorized(any(), any(), anyInt(), any())).thenReturn(7L, 8L, 9L, 10L, 11L, 12L, 13L, 14L, 15L, 16L, 17L, 18L);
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

    @Test
    void anInvoiceIsCancelledOnceWithACreditNoteAndAdjustedWithPartialOnes() throws Exception {
        String response = mvc.perform(dashboard(post("/internal/dashboard/invoices").param("environment", "test"), session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"invoice": {"point_of_sale": 1, "voucher_type": "invoice_c", "amounts": {"total": 8900},
                                  "receiver": {"document_type": "cuit", "document_number": 30712345671,
                                               "vat_condition_id": 1, "name": "Estudio Pérez SRL"}},
                                 "collection": {"due_date": null, "auto_remind": false}}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String id = JsonPath.read(response, "$.id");
        String notes = "/internal/dashboard/invoices/" + id + "/notes";

        mvc.perform(dashboard(post(notes).param("environment", "test"), session).header("Idempotency-Key", "n-1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"kind\": \"credit\", \"amount\": 9000}"))
                .andExpect(status().isBadRequest());
        mvc.perform(dashboard(post(notes).param("environment", "test"), session).header("Idempotency-Key", "n-2")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"kind\": \"credit\", \"amount\": 900.50}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.voucher_type").value("credit_note_c"));
        mvc.perform(dashboard(post(notes).param("environment", "test"), session).header("Idempotency-Key", "n-3")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"kind\": \"debit\", \"amount\": 120}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.voucher_type").value("debit_note_c"));

        mvc.perform(dashboard(post(notes).param("environment", "test"), session).header("Idempotency-Key", "n-4")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"kind\": \"credit\", \"description\": \"Error en el monto\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.voucher_type").value("credit_note_c"));
        // Cancelled: no longer owed, marked in the list, and it cannot be cancelled twice
        mvc.perform(dashboard(get("/internal/dashboard/invoices").param("environment", "test")
                        .param("q", "30712345671"), session))
                .andExpect(jsonPath("$.invoices[?(@.id == '" + id + "')].cancelled").value(true))
                .andExpect(jsonPath("$.invoices[?(@.id == '" + id + "')].collection").value(org.hamcrest.Matchers.contains((Object) null)));
        mvc.perform(dashboard(post(notes).param("environment", "test"), session).header("Idempotency-Key", "n-5")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"kind\": \"credit\"}"))
                .andExpect(status().isBadRequest());
        // Notes go on invoices, not on other notes; and not on someone else's invoice
        mvc.perform(dashboard(post(notes).param("environment", "test"), otherSession).header("Idempotency-Key", "n-6")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"kind\": \"debit\", \"amount\": 10}"))
                .andExpect(status().isNotFound());
        // The detail shows the notes on it, and cancelling after a partial credit took only what was left
        String detail = mvc.perform(dashboard(get("/internal/dashboard/invoices/" + id).param("environment", "test"), session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoice.credited").value(9020.0))
                .andExpect(jsonPath("$.invoice.debited").value(120.0))
                .andExpect(jsonPath("$.invoice.owed").value(0.0))
                .andExpect(jsonPath("$.invoice.cancelled").value(true))
                .andExpect(jsonPath("$.notes_on_it.length()").value(3))
                .andExpect(jsonPath("$.receiver_vat_condition_id").value(1))
                .andExpect(jsonPath("$.events").isArray())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String lastNote = JsonPath.read(detail, "$.notes_on_it[2].id");
        mvc.perform(dashboard(get("/internal/dashboard/invoices/" + lastNote).param("environment", "test"), session))
                .andExpect(jsonPath("$.invoice.total").value(8119.5))
                .andExpect(jsonPath("$.original.id").value(id));
        mvc.perform(dashboard(get("/internal/dashboard/invoices/" + id).param("environment", "test"), otherSession))
                .andExpect(status().isNotFound());
    }

    @Test
    void theBillingOverviewAndCustomerCorrections() throws Exception {
        mvc.perform(dashboard(post("/internal/dashboard/invoices").param("environment", "test"), session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"invoice": {"point_of_sale": 1, "voucher_type": "invoice_c", "amounts": {"total": 1000},
                                  "receiver": {"document_type": "dni", "document_number": 18351659, "name": "Ana"}},
                                 "collection": {"due_date": "2020-01-01"}}
                                """))
                .andExpect(status().isOk());

        mvc.perform(dashboard(get("/internal/dashboard/billing").param("environment", "test"), session))
                .andExpect(jsonPath("$.month_amount").value(1000.0))
                .andExpect(jsonPath("$.month_invoices").value(1))
                .andExpect(jsonPath("$.unpaid").value(1))
                .andExpect(jsonPath("$.overdue_amount").value(1000.0))
                .andExpect(jsonPath("$.customers").value(1));

        // No email on the invoice: reminders need the one the company adds to the customer
        mvc.perform(dashboard(put("/internal/dashboard/customers/dni/18351659").param("environment", "test"), session)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\": \"no-es-un-email\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(dashboard(put("/internal/dashboard/customers/dni/18351659").param("environment", "test"), session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Ana Gómez\", \"email\": \"ana@cliente.test\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(dashboard(get("/internal/dashboard/customers").param("environment", "test"), session))
                .andExpect(jsonPath("$[0].name").value("Ana Gómez"))
                .andExpect(jsonPath("$[0].email").value("ana@cliente.test"));
        String invoice = JsonPath.read(mvc.perform(dashboard(get("/internal/dashboard/invoices")
                        .param("environment", "test"), session))
                .andExpect(jsonPath("$.invoices[0].receiver_email").value("ana@cliente.test"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8), "$.invoices[0].id");
        mvc.perform(dashboard(post("/internal/dashboard/invoices/" + invoice + "/remind").param("environment", "test"), session))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.email").value("ana@cliente.test"));
    }

    /** @return the session token and the company id */
    private String[] signUp() throws Exception {
        String email = "collect-" + System.nanoTime() + "@example.com";
        String response = mvc.perform(post("/internal/auth/signup")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-Client-Ip", "10." + java.util.concurrent.ThreadLocalRandom.current().nextInt(1, 250) + "." + java.util.concurrent.ThreadLocalRandom.current().nextInt(1, 250) + ".7")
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
