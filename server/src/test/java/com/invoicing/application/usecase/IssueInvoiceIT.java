package com.invoicing.application.usecase;

import com.invoicing.domain.message.Message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.port.in.IssueInvoiceUseCase;
import com.invoicing.application.port.in.IssueResult;
import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.AuthorityInvoicingException;
import com.invoicing.application.port.out.AuthorityInvoicingPort;
import com.invoicing.application.port.out.AuthorityInvoicingPort.RegisteredVoucher;
import com.invoicing.application.port.out.AuthorityInvoicingPort.CaeResponse;
import com.invoicing.application.port.out.IdempotencyConflictException;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.support.TestInvoices;
import com.invoicing.support.PostgresIntegrationTest;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Full use case against PostgreSQL with RLS; only the tax authority and the credentials are doubles. */
@SpringBootTest
class IssueInvoiceIT extends PostgresIntegrationTest {

    private static final AccessTicket TICKET =
            new AccessTicket("T", "S", Instant.now(), Instant.now().plus(Duration.ofHours(12)));
    private static final LocalDate EXPIRY = LocalDate.of(2026, 11, 17);

    @Autowired
    private IssueInvoiceUseCase issueInvoice;

    @Autowired
    private InvoiceRepository invoices;

    @Autowired
    private com.invoicing.application.port.out.DashboardRepository dashboardRepository;

    @Autowired
    private com.invoicing.application.port.in.ReconcileInvoicesUseCase reconcileInvoices;

    @MockitoBean
    private CredentialPort credentials;

    @MockitoBean
    private AuthorityAuthenticationPort authentication;

    @MockitoBean
    private AuthorityInvoicingPort wsfe;

    private TenantContext context;

    @BeforeEach
    void prepare() throws SQLException {
        context = new TenantContext(UUID.randomUUID(), Environment.TEST);
        UUID credentialId = UUID.randomUUID();
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO tenants (id, legal_name, contact_email) VALUES ('%s', 'T', 't@t')"
                    .formatted(context.tenantId()));
            statement.execute("""
                    INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                        certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id, certificate_sha256,
                        valid_from, valid_until)
                    VALUES ('%s', '%s', 'TEST', '\\x00', '\\x01', '\\x00', '\\x00', '\\x00', 'k', '\\x00',
                        now(), now() + interval '1 year')
                    """.formatted(credentialId, context.tenantId()));
        }
        when(credentials.getActive(any(), any())).thenReturn(new DecryptedCredential(
                credentialId, context.tenantId(), Environment.TEST, 20999999995L, new byte[0], new byte[0], new byte[32]));
        when(authentication.getTicket(any(), any())).thenReturn(TICKET);
        when(wsfe.lastAuthorized(any(), any(), anyInt(), any())).thenReturn(0L);
    }

    @Test
    void persistsTheAuthorizedInvoiceAndItsHistory() throws SQLException {
        when(wsfe.requestCae(any(), any(), any(), anyLong())).thenReturn(new CaeResponse(true, "76451234567890",
                EXPIRY, List.of(new AuthorityMessage(10217, "Observation")), List.of()));

        IssueResult result = issue("key-1", TestInvoices.invoiceA());

        assertThat(result.status()).isEqualTo(InvoiceStatus.AUTHORIZED);
        assertThat(result.number()).isEqualTo(1);
        assertThat(result.observations()).containsExactly(new AuthorityMessage(10217, "Observation"));
        assertThat(columns(result.invoiceId(),
                "status, voucher_number, cae, cae_due_date, authority_result, total_amount, receiver_vat_condition_id"))
                .containsExactly("AUTHORIZED", "1", "76451234567890", "2026-11-17", "A", "121.00", "1");
        assertThat(history(result.invoiceId())).containsExactly(
                "CREATED null>PENDING", "STATUS_CHANGED PENDING>PROCESSING", "STATUS_CHANGED PROCESSING>AUTHORIZED");
    }

    @Test
    void theInvoiceListFindsItByNumberCaeAndStatus() {
        when(wsfe.requestCae(any(), any(), any(), anyLong())).thenReturn(new CaeResponse(true, "76451234567890",
                EXPIRY, List.of(), List.of()));
        IssueResult result = issue("key-list", TestInvoices.invoiceA());
        var all = new com.invoicing.application.port.out.DashboardRepository.InvoiceSearch(null, null, null, null, null, null);

        var byPointAndNumber = dashboardRepository.invoices(context.tenantId(), Environment.TEST,
                new com.invoicing.application.port.out.DashboardRepository.InvoiceSearch(result.number(), 1, null, null,
                        null, null), 0, 10);
        var byCae = dashboardRepository.invoices(context.tenantId(), Environment.TEST,
                new com.invoicing.application.port.out.DashboardRepository.InvoiceSearch(null, null, "76451234567890",
                        List.of("AUTHORIZED"), null, null), 0, 10);
        var rejected = dashboardRepository.invoices(context.tenantId(), Environment.TEST,
                new com.invoicing.application.port.out.DashboardRepository.InvoiceSearch(null, null, null,
                        List.of("REJECTED", "FAILED"), null, null), 0, 10);

        assertThat(dashboardRepository.invoices(context.tenantId(), Environment.TEST, all, 0, 10))
                .singleElement().satisfies(row -> {
                    assertThat(row.id()).isEqualTo(result.invoiceId());
                    assertThat(row.cae()).isEqualTo("76451234567890");
                    assertThat(row.total()).isEqualByComparingTo("121");
                });
        assertThat(byPointAndNumber).hasSize(1);
        assertThat(byCae).hasSize(1);
        assertThat(rejected).isEmpty();
        assertThat(dashboardRepository.invoices(context.tenantId(), Environment.LIVE, all, 0, 10)).isEmpty();
    }

    @Test
    void idempotencyReturnsTheSameInvoiceAndDetectsConflicts() {
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenReturn(new CaeResponse(true, "76451234567890", EXPIRY, List.of(), List.of()));

        IssueResult first = issue("key-1", TestInvoices.invoiceA());
        IssueResult second = issue("key-1", TestInvoices.invoiceA());

        assertThat(second).isEqualTo(first);
        verify(wsfe, times(1)).requestCae(any(), any(), any(), anyLong());
        assertThatThrownBy(() -> issue("key-1", TestInvoices.invoiceA(new BigDecimal("200.00"))))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void rejectionReleasesTheNumberForTheNextInvoice() throws SQLException {
        List<AuthorityMessage> errors = List.of(new AuthorityMessage(10013, "Invalid document"));
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenReturn(new CaeResponse(false, null, null, List.of(), errors))
                .thenReturn(new CaeResponse(true, "76451234567890", EXPIRY, List.of(), List.of()));

        IssueResult rejected = issue("key-1", TestInvoices.invoiceA());
        IssueResult approved = issue("key-2", TestInvoices.invoiceA());

        assertThat(rejected.status()).isEqualTo(InvoiceStatus.REJECTED);
        assertThat(rejected.errors()).isEqualTo(errors);
        assertThat(columns(rejected.invoiceId(), "voucher_number, authority_result")).containsExactly(null, "R");
        assertThat(approved.number()).isEqualTo(1);
    }

    @Test
    void lostResponseIsReconciledOnRetry() throws SQLException {
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenThrow(new AuthorityInvoicingException(AuthorityInvoicingException.Reason.UNCERTAIN_RESULT, Message.of("wsfe.callFailed", "FECAESolicitar")));
        IssueResult uncertain = issue("key-1", TestInvoices.invoiceA());
        assertThat(uncertain.status()).isEqualTo(InvoiceStatus.RECONCILING);
        assertThat(columns(uncertain.invoiceId(), "voucher_number")).containsExactly("1");

        when(wsfe.query(any(), any(), anyInt(), any(), anyLong())).thenReturn(Optional.of(
                new RegisteredVoucher(1, 80, TestInvoices.RECEIVER_CUIT, TestInvoices.DATE,
                        new BigDecimal("121.0"), "76451234567890", EXPIRY)));
        IssueResult resolved = issue("key-1", TestInvoices.invoiceA());

        assertThat(resolved.status()).isEqualTo(InvoiceStatus.AUTHORIZED);
        assertThat(resolved.cae()).isEqualTo("76451234567890");
        assertThat(history(resolved.invoiceId())).endsWith("STATUS_CHANGED RECONCILING>AUTHORIZED");
    }

    @Test
    void wsaaFailureIsLoggedAndTheInvoiceStaysPending() throws SQLException {
        when(authentication.getTicket(any(), any())).thenThrow(new AuthorityAuthenticationException(
                AuthorityAuthenticationException.Reason.AUTHORITY_UNAVAILABLE, "wsaa.unavailable", Message.of("wsaa.unreachable"), null));

        // With an idempotency key the client gets it PENDING and it is retried in the background
        assertThat(issue("key-1", TestInvoices.invoiceA()).status()).isEqualTo(InvoiceStatus.PENDING);
        assertThatThrownBy(() -> issue(null, TestInvoices.invoiceA(new BigDecimal("300.00"))))
                .isInstanceOf(AuthorityAuthenticationException.class);
        assertThat(invoices.findDueRetries(Instant.now().plus(Duration.ofMinutes(2)), 1000))
                .filteredOn(due -> due.tenantId().equals(context.tenantId()))
                .singleElement().satisfies(due -> assertThat(due.attempts()).isEqualTo(1));

        try (Connection connection = adminConnection(); Statement statement = connection.createStatement();
                ResultSet row = statement.executeQuery("""
                        SELECT i.status, l.event_type, l.authority_operation, l.error_code
                        FROM invoices i JOIN invoice_logs l ON l.invoice_id = i.id
                        WHERE i.tenant_id = '%s' ORDER BY l.id DESC LIMIT 1
                        """.formatted(context.tenantId()))) {
            assertThat(row.next()).isTrue();
            assertThat(List.of(row.getString(1), row.getString(2), row.getString(3), row.getString(4)))
                    .containsExactly("PENDING", "AUTHORITY_ERROR", "loginCms", "wsaa.unavailable");
        }
    }

    @Test
    void anotherTenantCannotSeeTheInvoice() {
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenReturn(new CaeResponse(true, "76451234567890", EXPIRY, List.of(), List.of()));
        IssueResult result = issue("key-1", TestInvoices.invoiceA());

        assertThatThrownBy(() -> invoices.get(UUID.randomUUID(), result.invoiceId()))
                .isInstanceOf(EmptyResultDataAccessException.class);
    }

    @Test
    void concurrentIssuesOnTheSamePointOfSaleAreNumberedWithoutCollisions() throws Exception {
        AtomicLong last = new AtomicLong();
        when(wsfe.lastAuthorized(any(), any(), anyInt(), any())).thenAnswer(i -> last.get());
        when(wsfe.requestCae(any(), any(), any(), anyLong())).thenAnswer(invocation -> {
            long number = invocation.getArgument(3);
            Thread.sleep(50);
            // Like the tax authority: only accepts the number after the last authorized one
            if (!last.compareAndSet(number - 1, number)) {
                return new CaeResponse(false, null, null, List.of(), List.of(new AuthorityMessage(10016, "No correlativo")));
            }
            return new CaeResponse(true, "7645123456789" + (number % 10), EXPIRY, List.of(), List.of());
        });

        CountDownLatch start = new CountDownLatch(1);
        List<Future<IssueResult>> futures = new ArrayList<>();
        try (ExecutorService threads = Executors.newFixedThreadPool(4)) {
            for (int i = 0; i < 4; i++) {
                InvoiceData data = TestInvoices.invoiceA(new BigDecimal(100 + i + ".00"));
                String key = "concurrente-" + i;
                futures.add(threads.submit(() -> {
                    start.await();
                    return issue(key, data);
                }));
            }
            start.countDown();
            List<Long> numbers = new ArrayList<>();
            for (Future<IssueResult> future : futures) {
                IssueResult result = future.get();
                assertThat(result.status()).isEqualTo(InvoiceStatus.AUTHORIZED);
                numbers.add(result.number());
            }
            assertThat(numbers).containsExactlyInAnyOrder(1L, 2L, 3L, 4L);
        }
    }

    @Test
    void reconcilerResolvesTheInvoiceWithoutAClientRetry() throws SQLException {
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenThrow(new AuthorityInvoicingException(AuthorityInvoicingException.Reason.UNCERTAIN_RESULT, Message.of("wsfe.callFailed", "FECAESolicitar")));
        IssueResult uncertain = issue("key-1", TestInvoices.invoiceA());
        when(wsfe.query(any(), any(), anyInt(), any(), anyLong())).thenReturn(Optional.of(
                new RegisteredVoucher(1, 80, TestInvoices.RECEIVER_CUIT, TestInvoices.DATE,
                        new BigDecimal("121.0"), "76451234567890", EXPIRY)));

        // Just created, so it is left alone: an issue could be in progress
        assertThat(reconcileInvoices.reconcilePending().authorized()).isZero();

        // Simulates 10 minutes passing. Without disabling triggers, set_updated_at would overwrite the value with now().
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("SET session_replication_role = replica");
            statement.execute("UPDATE invoices SET updated_at = now() - interval '10 minutes' WHERE id = '%s'"
                    .formatted(uncertain.invoiceId()));
        }
        assertThat(reconcileInvoices.reconcilePending().authorized()).isEqualTo(1);

        assertThat(columns(uncertain.invoiceId(), "status, cae, voucher_number"))
                .containsExactly("AUTHORIZED", "76451234567890", "1");
    }

    @Autowired
    private com.invoicing.application.port.in.InvoiceDocumentUseCase documents;

    @Test
    void theAuthorizedInvoiceIsPrintedWithItsDetailsAndTheCompanyData() throws Exception {
        when(wsfe.requestCae(any(), any(), any(), anyLong())).thenReturn(new CaeResponse(true, "76451234567890",
                EXPIRY, List.of(), List.of()));
        when(credentials.cuitOf(any(), any())).thenReturn(20999999995L);
        var details = new com.invoicing.domain.invoice.PrintDetails("ACME SA", "Av. Siempre Viva 742", null,
                List.of(new com.invoicing.domain.invoice.PrintDetails.LineItem("Plan mensual", BigDecimal.ONE,
                        new BigDecimal("100"))), "Pedido 8812");
        IssueResult result = issueInvoice.issue(context, new IssueInvoiceCommand("key-pdf", TestInvoices.invoiceA(), details));
        // A retry with other details keeps the first ones
        issueInvoice.issue(context, new IssueInvoiceCommand("key-pdf", TestInvoices.invoiceA(),
                new com.invoicing.domain.invoice.PrintDetails("Other", null, null, null, null)));
        documents.saveProfile(context.tenantId(), new com.invoicing.domain.invoice.IssuerProfile("Mi Empresa SA",
                null, "Calle 1, Paraná", com.invoicing.domain.invoice.IssuerProfile.VatCondition.REGISTERED, null,
                LocalDate.of(2020, 1, 2)));

        var stored = invoices.findStored(context, result.invoiceId()).orElseThrow();
        assertThat(stored.data()).isEqualTo(TestInvoices.invoiceA());
        assertThat(stored.details()).isEqualTo(details);

        var pdf = documents.pdf(context, result.invoiceId());
        assertThat(pdf.fileName()).isEqualTo("factura-a-0001-00000001.pdf");
        String text = com.invoicing.infrastructure.document.PdfText.of(pdf.content());
        assertThat(text).contains("Mi Empresa SA", "ACME SA", "Plan mensual", "Pedido 8812", "76451234567890",
                "20-99999999-5", "IVA Responsable Inscripto", "SIN VALIDEZ FISCAL");
    }

    @Test
    void anInvoiceWithTheCustomerEmailIsEmailedWithThePdfAndCanBeResentUpToTheLimit() throws Exception {
        when(wsfe.requestCae(any(), any(), any(), anyLong())).thenReturn(new CaeResponse(true, "76451234567890",
                EXPIRY, List.of(), List.of()));
        when(credentials.cuitOf(any(), any())).thenReturn(20999999995L);
        String customer = "cliente-" + UUID.randomUUID() + "@example.com";
        var details = new com.invoicing.domain.invoice.PrintDetails("Juan", null, customer, null, null);

        IssueResult result = issueInvoice.issue(context, new IssueInvoiceCommand("key-mail", TestInvoices.invoiceA(), details));

        try (Connection connection = adminConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT subject, reply_to, attachment_name, length(attachment) FROM email_outbox WHERE recipient = ?")) {
            statement.setString(1, customer);
            ResultSet rs = statement.executeQuery();
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString(1)).isEqualTo("Factura A 00001-00000001 de CUIT 20999999995");
            assertThat(rs.getString(2)).isEqualTo("t@t");
            assertThat(rs.getString(3)).isEqualTo("factura-a-0001-00000001.pdf");
            assertThat(rs.getInt(4)).isGreaterThan(1000);
            assertThat(rs.next()).isFalse();
        }
        for (int i = 1; i < 5; i++) {
            assertThat(documents.email(context, result.invoiceId(), "otro@example.com")).isEqualTo("otro@example.com");
        }
        assertThatThrownBy(() -> documents.email(context, result.invoiceId(), null))
                .isInstanceOf(com.invoicing.application.port.in.InvalidDataException.class);
        assertThatThrownBy(() -> documents.email(context, result.invoiceId(), "not-an-email"))
                .isInstanceOf(com.invoicing.application.port.in.InvalidDataException.class);
    }

    @Autowired
    private com.invoicing.application.port.out.WebhookRepository webhooks;

    @Test
    void finalStatusesQueueASignedWebhookEventOnlyForCompaniesWithAnEndpoint() throws SQLException {
        when(wsfe.requestCae(any(), any(), any(), anyLong())).thenReturn(new CaeResponse(true, "76451234567890",
                EXPIRY, List.of(), List.of()));
        issue("key-before-endpoint", TestInvoices.invoiceA());
        assertThat(webhooks.deliveries(context.tenantId(), Environment.TEST, 10)).isEmpty();

        when(wsfe.lastAuthorized(any(), any(), anyInt(), any())).thenReturn(1L);
        var endpoint = webhooks.save(context.tenantId(), Environment.TEST, "https://example.com/hooks");
        assertThat(endpoint.secret()).startsWith("whsec_");
        IssueResult result = issue("key-webhook", TestInvoices.invoiceA(new BigDecimal("200.00")));
        assertThat(webhooks.enqueueTest(context.tenantId(), Environment.TEST)).isTrue();
        assertThat(webhooks.enqueueTest(context.tenantId(), Environment.LIVE)).isFalse();

        var deliveries = webhooks.deliveries(context.tenantId(), Environment.TEST, 10);
        assertThat(deliveries).extracting(d -> d.eventType()).containsExactlyInAnyOrder("invoice.authorized", "webhook.test");
        assertThat(deliveries).filteredOn(d -> d.eventType().equals("invoice.authorized")).singleElement()
                .satisfies(d -> assertThat(d.invoiceId()).isEqualTo(result.invoiceId()));
        String payload;
        try (Connection connection = adminConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT payload FROM webhook_deliveries WHERE invoice_id = ?")) {
            statement.setObject(1, result.invoiceId());
            ResultSet rs = statement.executeQuery();
            rs.next();
            payload = rs.getString(1);
        }
        assertThat(payload).contains("\"type\":\"invoice.authorized\"", "\"livemode\":false",
                "\"id\":\"" + result.invoiceId() + "\"", "\"status\":\"authorized\"", "\"cae\":\"76451234567890\"",
                "\"voucher_type\":\"invoice_a\"");
        // Another company never sees them
        assertThat(webhooks.deliveries(UUID.randomUUID(), Environment.TEST, 10)).isEmpty();
    }

    private IssueResult issue(String key, InvoiceData data) {
        return issueInvoice.issue(context, new IssueInvoiceCommand(key, data));
    }

    private static List<String> columns(UUID invoiceId, String columns) throws SQLException {
        try (Connection connection = adminConnection();
                PreparedStatement query = connection.prepareStatement(
                        "SELECT " + columns + " FROM invoices WHERE id = ?")) {
            query.setObject(1, invoiceId);
            try (ResultSet row = query.executeQuery()) {
                assertThat(row.next()).isTrue();
                List<String> values = new ArrayList<>();
                for (int i = 1; i <= row.getMetaData().getColumnCount(); i++) {
                    values.add(row.getString(i));
                }
                return values;
            }
        }
    }

    private static List<String> history(UUID invoiceId) throws SQLException {
        try (Connection connection = adminConnection();
                PreparedStatement query = connection.prepareStatement("""
                        SELECT event_type || ' ' || coalesce(previous_status, 'null') || '>' || coalesce(new_status, 'null')
                        FROM invoice_logs WHERE invoice_id = ? ORDER BY id
                        """)) {
            query.setObject(1, invoiceId);
            try (ResultSet rows = query.executeQuery()) {
                List<String> events = new ArrayList<>();
                while (rows.next()) {
                    events.add(rows.getString(1));
                }
                return events;
            }
        }
    }
}
