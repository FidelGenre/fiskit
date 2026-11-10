package com.invoicing.presentation.rest.v1.controller;

import com.invoicing.domain.message.Message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.port.in.AuthenticateApiKeyUseCase;
import com.invoicing.application.port.in.GetInvoiceUseCase;
import com.invoicing.application.port.in.IssueInvoiceUseCase;
import com.invoicing.application.port.in.InvoiceNotFoundException;
import com.invoicing.application.port.in.IssueResult;
import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.AuthorityInvoicingException;
import com.invoicing.application.port.out.IdempotencyConflictException;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.infrastructure.config.ClockConfiguration;
import com.invoicing.presentation.rest.error.ApiErrors;
import com.invoicing.presentation.rest.v1.mapper.InvoiceApiMapper;
import com.invoicing.presentation.security.SecurityConfiguration;
import com.invoicing.support.TestInvoices;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(InvoiceController.class)
@Import({SecurityConfiguration.class, InvoiceApiMapper.class, ApiErrors.class, ClockConfiguration.class})
class InvoiceControllerTest {

    private static final String KEY = "sk_test_" + "a".repeat(32);
    private static final TenantContext CONTEXT = new TenantContext(UUID.randomUUID(), Environment.TEST);
    private static final UUID ID = UUID.fromString("0b4bd6b1-5a1e-4c55-9d0e-7f6c7b1a2c3d");
    private static final String INVOICE_A = """
            {
              "point_of_sale": 1,
              "voucher_type": "invoice_a",
              "concept": "products",
              "date": "2026-11-07",
              "receiver": {"document_type": "cuit", "document_number": %s, "vat_condition_id": 1},
              "amounts": {"total": 121.00, "net": 100.00, "vat": 21.00},
              "vat_breakdown": [{"rate": "21", "taxable_base": 100.00, "amount": 21.00}]%s
            }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private IssueInvoiceUseCase issueInvoice;

    @MockitoBean
    private GetInvoiceUseCase getInvoice;

    @MockitoBean
    private com.invoicing.application.port.in.InvoiceDocumentUseCase documents;

    @MockitoBean
    private AuthenticateApiKeyUseCase authenticate;

    @MockitoBean
    private com.invoicing.application.port.in.AuthenticateDashboardUseCase authenticateDashboard;

    @MockitoBean
    private com.invoicing.application.port.in.RateLimitUseCase limit;

    @MockitoBean
    private com.invoicing.application.port.in.PlatformAdminUseCase platform;

    @MockitoBean
    private com.invoicing.application.port.in.ConnectAuthorityUseCase settings;

    @BeforeEach
    void prepare() {
        when(authenticate.authenticate(anyString())).thenReturn(Optional.empty());
        when(authenticate.authenticate(KEY)).thenReturn(Optional.of(CONTEXT));
        when(limit.api(any())).thenReturn(new com.invoicing.application.port.in.RateLimitUseCase.Usage(
                true, 600, 599, java.time.Duration.ofSeconds(30)));
    }

    @Test
    void withoutApiKeyReturns401WithErrorFormat() throws Exception {
        mvc.perform(post("/v1/invoices").contentType(MediaType.APPLICATION_JSON).content(invoiceA()))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Request-Id", startsWith("req_")))
                .andExpect(jsonPath("$.error.type").value("authentication_error"))
                .andExpect(jsonPath("$.error.code").value("api_key_missing"))
                .andExpect(jsonPath("$.error.request_id", startsWith("req_")));
    }

    @Test
    void invalidApiKeyReturns401() throws Exception {
        mvc.perform(post("/v1/invoices").header("Authorization", "Bearer sk_test_" + "z".repeat(32))
                        .contentType(MediaType.APPLICATION_JSON).content(invoiceA()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("api_key_invalid"));
    }

    @Test
    void authorizedInvoiceReturns200InSnakeCase() throws Exception {
        when(issueInvoice.issue(any(), any())).thenReturn(result(InvoiceStatus.AUTHORIZED, List.of()));

        create(invoiceA(), "key-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ID.toString()))
                .andExpect(jsonPath("$.object").value("invoice"))
                .andExpect(jsonPath("$.status").value("authorized"))
                .andExpect(jsonPath("$.voucher_type").value("invoice_a"))
                .andExpect(jsonPath("$.number").value(42))
                .andExpect(jsonPath("$.cae").value("76451234567890"))
                .andExpect(jsonPath("$.cae_due_date").value("2026-11-17"))
                .andExpect(jsonPath("$.authority_observations").isArray());

        ArgumentCaptor<IssueInvoiceCommand> command = ArgumentCaptor.forClass(IssueInvoiceCommand.class);
        verify(issueInvoice).issue(eq(CONTEXT), command.capture());
        assertThat(command.getValue().idempotencyKey()).isEqualTo("key-1");
        assertThat(command.getValue().data()).isEqualTo(TestInvoices.invoiceA());
    }

    @Test
    void withoutDateUsesTodayInArgentina() throws Exception {
        when(issueInvoice.issue(any(), any())).thenReturn(result(InvoiceStatus.AUTHORIZED, List.of()));

        create(invoiceA().replace("\"date\": \"2026-11-07\",", ""), null).andExpect(status().isOk());

        ArgumentCaptor<IssueInvoiceCommand> command = ArgumentCaptor.forClass(IssueInvoiceCommand.class);
        verify(issueInvoice).issue(eq(CONTEXT), command.capture());
        assertThat(command.getValue().data().date())
                .isEqualTo(LocalDate.now(ZoneId.of("America/Argentina/Buenos_Aires")));
        assertThat(command.getValue().idempotencyKey()).isNull();
    }

    @Test
    void authorityRejectionReturns400WithReasonsAndInvoice() throws Exception {
        List<AuthorityMessage> errors = List.of(new AuthorityMessage(10013, "Invalid document"));
        when(issueInvoice.issue(any(), any())).thenReturn(result(InvoiceStatus.REJECTED, errors));

        create(invoiceA(), "key-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.type").value("authority_error"))
                .andExpect(jsonPath("$.error.code").value("invoice_rejected"))
                .andExpect(jsonPath("$.error.authority_errors[0].code").value(10013))
                .andExpect(jsonPath("$.error.authority_errors[0].message").value("Invalid document"))
                .andExpect(jsonPath("$.error.invoice.status").value("rejected"))
                .andExpect(jsonPath("$.error.invoice.number").doesNotExist());
    }

    @Test
    void invoicePendingReconciliationReturns202() throws Exception {
        when(issueInvoice.issue(any(), any())).thenReturn(result(InvoiceStatus.RECONCILING, List.of()));

        create(invoiceA(), "key-1")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("reconciling"));
    }

    @Test
    void invalidCuitReportsTheFieldWithItsJsonName() throws Exception {
        create(invoiceA("20111111113", ""), "key-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.type").value("invalid_request_error"))
                .andExpect(jsonPath("$.error.code").value("parameter_invalid"))
                .andExpect(jsonPath("$.error.param").value("receiver.document_number"));
    }

    @Test
    void missingRequiredFieldIsReportedAsParameterMissing() throws Exception {
        create(invoiceA().replace("\"voucher_type\": \"invoice_a\",", ""), "key-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("parameter_missing"))
                .andExpect(jsonPath("$.error.param").value("voucher_type"))
                .andExpect(jsonPath("$.error.message").value("The required field voucher_type is missing"))
                .andExpect(header().string("Content-Language", "en"));
    }

    @Test
    void publicApiErrorsAreAlwaysInEnglish() throws Exception {
        mvc.perform(post("/v1/invoices")
                        .header("Authorization", "Bearer " + KEY)
                        .header("Idempotency-Key", "key-1")
                        .header("Accept-Language", "es-AR,es;q=0.9,en;q=0.8")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invoiceA().replace("\"voucher_type\": \"invoice_a\",", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("parameter_missing"))
                .andExpect(jsonPath("$.error.message").value("The required field voucher_type is missing"))
                .andExpect(header().string("Content-Language", "en"));
    }

    @Test
    void publicApiSecurityErrorsAreAlsoInEnglish() throws Exception {
        mvc.perform(post("/v1/invoices").header("Accept-Language", "es")
                        .contentType(MediaType.APPLICATION_JSON).content(invoiceA()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value(startsWith("The API key is missing")));
    }

    @Test
    void withoutPointOfSaleTheEnvironmentDefaultIsUsed() throws Exception {
        when(settings.defaultPointOfSale(CONTEXT.tenantId(), Environment.TEST)).thenReturn(Optional.of(1));
        when(issueInvoice.issue(any(), any())).thenReturn(result(InvoiceStatus.AUTHORIZED, List.of()));

        create(invoiceA().replace("\"point_of_sale\": 1,", ""), "key-1").andExpect(status().isOk());

        ArgumentCaptor<IssueInvoiceCommand> command = ArgumentCaptor.forClass(IssueInvoiceCommand.class);
        verify(issueInvoice).issue(eq(CONTEXT), command.capture());
        assertThat(command.getValue().data()).isEqualTo(TestInvoices.invoiceA());
    }

    @Test
    void theMinimalInvoiceCIsToAFinalConsumerForProducts() throws Exception {
        when(settings.defaultPointOfSale(CONTEXT.tenantId(), Environment.TEST)).thenReturn(Optional.of(1));
        when(issueInvoice.issue(any(), any())).thenReturn(result(InvoiceStatus.AUTHORIZED, List.of()));

        create("""
                {"voucher_type": "invoice_c", "amounts": {"total": 1500}}
                """, "key-1").andExpect(status().isOk());

        ArgumentCaptor<IssueInvoiceCommand> command = ArgumentCaptor.forClass(IssueInvoiceCommand.class);
        verify(issueInvoice).issue(eq(CONTEXT), command.capture());
        var data = command.getValue().data();
        assertThat(data.concept()).isEqualTo(com.invoicing.domain.invoice.InvoiceConcept.PRODUCTS);
        assertThat(data.receiver()).isEqualTo(new com.invoicing.domain.invoice.Receiver(
                com.invoicing.domain.invoice.DocumentKind.FINAL_CONSUMER, 0, 5));
        assertThat(data.amounts().net()).isEqualByComparingTo("1500");
        assertThat(data.vatBreakdown()).isEmpty();
    }

    @Test
    void withTheVatRateTheApiComputesNetVatAndBreakdown() throws Exception {
        when(settings.defaultPointOfSale(CONTEXT.tenantId(), Environment.TEST)).thenReturn(Optional.of(1));
        when(issueInvoice.issue(any(), any())).thenReturn(result(InvoiceStatus.AUTHORIZED, List.of()));

        create("""
                {"voucher_type": "invoice_b", "receiver": {"document_type": "dni", "document_number": 30111222},
                 "amounts": {"total": 100, "vat_rate": "21"}}
                """, "key-1").andExpect(status().isOk());

        ArgumentCaptor<IssueInvoiceCommand> command = ArgumentCaptor.forClass(IssueInvoiceCommand.class);
        verify(issueInvoice).issue(eq(CONTEXT), command.capture());
        var data = command.getValue().data();
        assertThat(data.receiver().vatConditionId()).isEqualTo(5);
        assertThat(data.amounts().net()).isEqualByComparingTo("82.64");
        assertThat(data.amounts().vat()).isEqualByComparingTo("17.36");
        assertThat(data.vatBreakdown()).singleElement().satisfies(line -> {
            assertThat(line.taxableBase()).isEqualByComparingTo("82.64");
            assertThat(line.amount()).isEqualByComparingTo("17.36");
        });
    }

    @Test
    void theShortcutsExplainWhatIsMissing() throws Exception {
        when(settings.defaultPointOfSale(any(), any())).thenReturn(Optional.of(1));

        create("""
                {"voucher_type": "invoice_b", "amounts": {"total": 121}}
                """, "key-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("amounts.vat_rate"));
        create("""
                {"voucher_type": "invoice_a", "amounts": {"total": 121, "vat_rate": "21"}}
                """, "key-2")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("receiver"));
        create("""
                {"voucher_type": "invoice_b", "amounts": {"total": 121, "net": 100, "vat": 21, "vat_rate": "21"}}
                """, "key-3")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("amounts.vat_rate"));
    }

    @Test
    void withoutPointOfSaleOrDefaultTheFieldIsReported() throws Exception {
        when(settings.defaultPointOfSale(any(), any())).thenReturn(Optional.empty());

        create(invoiceA().replace("\"point_of_sale\": 1,", ""), "key-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("point_of_sale"));
    }

    @Test
    void unknownFieldIsRejected() throws Exception {
        create(invoiceA("20111111112", ", \"discount\": 5"), "key-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("parameter_unknown"))
                .andExpect(jsonPath("$.error.param").value("discount"));
    }

    @Test
    void invalidEnumValueReportsTheField() throws Exception {
        create(invoiceA().replace("\"rate\": \"21\"", "\"rate\": \"22\""), "key-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("parameter_invalid"))
                .andExpect(jsonPath("$.error.param").value("vat_breakdown[0].rate"));
    }

    @Test
    void malformedJsonIsReportedAsSuch() throws Exception {
        create("{\"point_of_sale\": ", "key-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("invalid_json"));
    }

    @Test
    void reusingAKeyWithOtherDataReturns409() throws Exception {
        when(issueInvoice.issue(any(), any())).thenThrow(new IdempotencyConflictException("key-1"));

        create(invoiceA(), "key-1")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.type").value("idempotency_error"))
                .andExpect(jsonPath("$.error.code").value("idempotency_key_reused"));
    }

    @Test
    void authorityUnavailableReturns503WithRetryAfter() throws Exception {
        when(issueInvoice.issue(any(), any())).thenThrow(new AuthorityInvoicingException(
                AuthorityInvoicingException.Reason.AUTHORITY_UNAVAILABLE, Message.of("wsfe.callFailed", "FECAESolicitar")));

        create(invoiceA(), "key-1")
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.error.code").value("authority_unavailable"));
    }

    @Test
    void invalidCertificateReturns400WithoutSoapDetails() throws Exception {
        when(issueInvoice.issue(any(), any())).thenThrow(new AuthorityAuthenticationException(
                AuthorityAuthenticationException.Reason.INVALID_CREDENTIAL, "cms.cert.expired", Message.of("pem.certificate.expired", "2026-01-01T00:00:00Z"), null));

        create(invoiceA(), "key-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("certificate_invalid"))
                .andExpect(jsonPath("$.error.message").value("The certificate expired on 2026-01-01T00:00:00Z"));
    }

    @Test
    void unexpectedErrorDoesNotExposeDetails() throws Exception {
        when(issueInvoice.issue(any(), any())).thenThrow(new IllegalStateException("password=secreta"));

        create(invoiceA(), "key-1")
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("internal_error"))
                .andExpect(jsonPath("$.error.message", startsWith("Internal error")));
    }

    @Test
    void retrievesAnInvoice() throws Exception {
        when(getInvoice.get(CONTEXT, ID)).thenReturn(result(InvoiceStatus.AUTHORIZED, List.of()));

        mvc.perform(get("/v1/invoices/" + ID).header("Authorization", "Bearer " + KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("authorized"))
                .andExpect(jsonPath("$.cae").value("76451234567890"));
    }

    @Test
    void missingInvoiceOrInvalidIdReturns404() throws Exception {
        when(getInvoice.get(CONTEXT, ID)).thenThrow(new InvoiceNotFoundException(ID));

        mvc.perform(get("/v1/invoices/" + ID).header("Authorization", "Bearer " + KEY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("resource_missing"));
        mvc.perform(get("/v1/invoices/not-a-uuid").header("Authorization", "Bearer " + KEY))
                .andExpect(status().isNotFound());
    }

    @Test
    void thePdfIsDownloadedWithItsFileNameAndErrorsStayJson() throws Exception {
        when(documents.pdf(CONTEXT, ID)).thenReturn(new com.invoicing.application.port.in.InvoiceDocumentUseCase.Document(
                "factura-a-0001-00000042.pdf", "%PDF-1.7".getBytes()));

        mvc.perform(get("/v1/invoices/" + ID + "/pdf").header("Authorization", "Bearer " + KEY))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", "inline; filename=\"factura-a-0001-00000042.pdf\""))
                .andExpect(content().string("%PDF-1.7"));

        UUID other = UUID.randomUUID();
        when(documents.pdf(CONTEXT, other)).thenThrow(new InvoiceNotFoundException(other));
        mvc.perform(get("/v1/invoices/" + other + "/pdf").header("Authorization", "Bearer " + KEY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("resource_missing"));
    }

    @Test
    void receiverNameItemsAndNotesGoToThePrintDetailsAndNotToTheTaxData() throws Exception {
        when(issueInvoice.issue(any(), any())).thenReturn(result(InvoiceStatus.AUTHORIZED, List.of()));

        create("""
                {"point_of_sale": 1, "voucher_type": "invoice_c", "amounts": {"total": 1500},
                 "receiver": {"name": "Juan Pérez", "email": "juan@example.com"},
                 "items": [{"description": "Plan mensual", "unit_price": 1500}], "notes": "Pedido 8812"}
                """, null).andExpect(status().isOk());

        ArgumentCaptor<IssueInvoiceCommand> command = ArgumentCaptor.forClass(IssueInvoiceCommand.class);
        verify(issueInvoice).issue(eq(CONTEXT), command.capture());
        assertThat(command.getValue().data().receiver().documentType())
                .isEqualTo(com.invoicing.domain.invoice.DocumentKind.FINAL_CONSUMER);
        assertThat(command.getValue().details().receiverName()).isEqualTo("Juan Pérez");
        assertThat(command.getValue().details().items()).singleElement()
                .satisfies(item -> assertThat(item.quantity()).isEqualByComparingTo("1"));
        assertThat(command.getValue().details().notes()).isEqualTo("Pedido 8812");
    }

    private ResultActions create(String body, String idempotencyKey) throws Exception {
        var payload = post("/v1/invoices")
                .header("Authorization", "Bearer " + KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (idempotencyKey != null) {
            payload.header("Idempotency-Key", idempotencyKey);
        }
        return mvc.perform(payload);
    }

    private static String invoiceA() {
        return invoiceA("20111111112", "");
    }

    private static String invoiceA(String receiverCuit, String extra) {
        return INVOICE_A.formatted(receiverCuit, extra);
    }

    private static IssueResult result(InvoiceStatus status, List<AuthorityMessage> errors) {
        boolean authorized = status == InvoiceStatus.AUTHORIZED;
        return new IssueResult(ID, status, 1, VoucherKind.INVOICE_A, authorized ? 42L : null,
                authorized ? "76451234567890" : null, authorized ? LocalDate.of(2026, 11, 17) : null,
                List.of(), errors);
    }
}
