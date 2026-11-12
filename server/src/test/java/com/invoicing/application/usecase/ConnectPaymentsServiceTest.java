package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.IssueInvoiceUseCase;
import com.invoicing.application.port.in.IssueResult;
import com.invoicing.application.port.in.LookupTaxpayerUseCase;
import com.invoicing.application.port.out.AuthoritySettingsRepository;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.PaymentConnectionRepository;
import com.invoicing.application.port.out.PaymentConnectionRepository.Connection;
import com.invoicing.application.port.out.PaymentConnectionRepository.Settings;
import com.invoicing.application.port.out.SellerPaymentsPort;
import com.invoicing.application.port.out.SellerPaymentsPort.Item;
import com.invoicing.application.port.out.SellerPaymentsPort.SellerPayment;
import com.invoicing.application.port.out.SellerPaymentsPort.Tokens;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.Amounts;
import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.InvoiceConcept;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.Receiver;
import com.invoicing.domain.invoice.Taxpayer;
import com.invoicing.domain.invoice.VatRateKind;
import com.invoicing.domain.invoice.VoucherKind;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ConnectPaymentsServiceTest {

    private static final DashboardSession SESSION = new DashboardSession(UUID.randomUUID(), UUID.randomUUID());
    private static final Instant NOW = Instant.parse("2026-11-10T15:00:00Z");
    private static final Tokens TOKENS = new Tokens("1170630456", "APP_USR-access", "TG-refresh", NOW.plusSeconds(15_552_000));

    private final SellerPaymentsPort provider = mock(SellerPaymentsPort.class);
    private final PaymentConnectionRepository connections = mock(PaymentConnectionRepository.class);
    private final IssueInvoiceUseCase issue = mock(IssueInvoiceUseCase.class);
    private final InvoiceRepository invoices = mock(InvoiceRepository.class);
    private final AuthoritySettingsRepository settings = mock(AuthoritySettingsRepository.class);
    private final LookupTaxpayerUseCase taxpayers = mock(LookupTaxpayerUseCase.class);
    private final ConnectPaymentsService service = new ConnectPaymentsService(provider, connections, issue, invoices,
            settings, taxpayers, Clock.fixed(NOW, ZoneOffset.UTC), "state-key".getBytes());

    @BeforeEach
    void prepare() {
        when(provider.available()).thenReturn(true);
        when(provider.authorizationUrl(any(), any())).thenAnswer(call -> "https://auth.test/?state=" + call.getArgument(0)
                + "&code_challenge=" + call.getArgument(1));
        when(settings.defaultPointOfSale(SESSION.tenantId(), Environment.LIVE)).thenReturn(Optional.of(1));
        when(issue.issue(any(), any())).thenReturn(new IssueResult(UUID.randomUUID(), InvoiceStatus.AUTHORIZED, 1,
                VoucherKind.INVOICE_C, 5L, "1", LocalDate.of(2026, 11, 20), List.of(), List.of()));
    }

    @Test
    void theSignedStateConnectsOnlyTheCompanyThatStartedIt() {
        String url = service.authorizationUrl(SESSION, Environment.LIVE);
        String state = stateOf(url);
        when(provider.exchange(eq("CODE"), any())).thenAnswer(call -> {
            // The verifier sent with the code matches the challenge of the authorization link
            assertThat(ConnectPaymentsService.challenge(call.getArgument(1))).isEqualTo(challengeOf(url));
            return TOKENS;
        });
        when(connections.find(SESSION.tenantId())).thenReturn(Optional.of(connection(Settings.DEFAULT)));

        service.connect(SESSION, "CODE", state);
        verify(connections).save(SESSION.tenantId(), Environment.LIVE, TOKENS);

        DashboardSession other = new DashboardSession(UUID.randomUUID(), UUID.randomUUID());
        assertThatThrownBy(() -> service.connect(other, "CODE", state)).isInstanceOf(InvalidDataException.class);
        assertThatThrownBy(() -> service.connect(SESSION, "CODE", state.replace('.', 'x')))
                .isInstanceOf(InvalidDataException.class);
        assertThatThrownBy(() -> service.connect(SESSION, "CODE", state + "x")).isInstanceOf(InvalidDataException.class);
    }

    @Test
    void anApprovedPaymentBecomesAnInvoiceCToTheIdentifiedPayer() {
        connected(Settings.DEFAULT);
        when(provider.payment("APP_USR-access", "123")).thenReturn(Optional.of(payment("approved", "DNI", "30111222",
                List.of(new Item("Remera", new BigDecimal("2"), new BigDecimal("750"))))));

        service.handleNotification("1170630456", "123");

        IssueInvoiceCommand command = issued();
        assertThat(command.idempotencyKey()).isEqualTo("mp:123");
        InvoiceData data = command.data();
        assertThat(data.type()).isEqualTo(VoucherKind.INVOICE_C);
        assertThat(data.amounts().total()).isEqualByComparingTo("1500");
        assertThat(data.receiver()).isEqualTo(new Receiver(DocumentKind.DNI, 30111222, 5));
        assertThat(command.details().receiverEmail()).isEqualTo("juan@example.com");
        assertThat(command.details().items()).singleElement()
                .satisfies(item -> assertThat(item.description()).isEqualTo("Remera"));
    }

    @Test
    void invoiceBSplitsTheVatAndAVatRegisteredPayerIsInvoicedAsAnUnidentifiedConsumer() {
        connected(new Settings(VoucherKind.INVOICE_B, VatRateKind.VAT_21, InvoiceConcept.PRODUCTS, true, true));
        when(provider.payment("APP_USR-access", "124")).thenReturn(Optional.of(new SellerPayment("124", "1170630456",
                "approved", new BigDecimal("1210"), "ARS", "CUIT", "30712345671", null, null, "Servicio", List.of(), null, null)));
        when(taxpayers.find(30712345671L)).thenReturn(Optional.of(new Taxpayer(30712345671L, "ACME", true, true,
                Taxpayer.VatCondition.REGISTERED, null, null)));

        service.handleNotification("1170630456", "124");

        InvoiceData data = issued().data();
        assertThat(data.amounts().net()).isEqualByComparingTo("1000");
        assertThat(data.amounts().vat()).isEqualByComparingTo("210");
        assertThat(data.receiver().documentType()).isEqualTo(DocumentKind.FINAL_CONSUMER);
    }

    @Test
    void aRefundIssuesTheCreditNoteOfItsInvoice() {
        connected(Settings.DEFAULT);
        TenantContext context = new TenantContext(SESSION.tenantId(), Environment.LIVE);
        Invoice original = new Invoice(UUID.randomUUID(), InvoiceStatus.AUTHORIZED, 1, VoucherKind.INVOICE_C, 9L, "1",
                LocalDate.of(2026, 11, 20), List.of(), List.of());
        InvoiceData data = new InvoiceData(1, VoucherKind.INVOICE_C, InvoiceConcept.PRODUCTS, LocalDate.of(2026, 11, 9),
                new Receiver(DocumentKind.FINAL_CONSUMER, 0, 5),
                new Amounts(new BigDecimal("1500"), null, new BigDecimal("1500"), null, null, null), List.of(), null,
                null, List.of());
        when(invoices.findByIdempotencyKey(context, "mp:125")).thenReturn(Optional.of(original));
        when(invoices.findStored(context, original.id()))
                .thenReturn(Optional.of(new InvoiceRepository.StoredInvoice(original, UUID.randomUUID(), data, null)));
        when(provider.payment("APP_USR-access", "125")).thenReturn(Optional.of(new SellerPayment("125", "1170630456",
                "refunded", new BigDecimal("1500"), "ARS", null, null, null, null, null, List.of(), null, null)));

        service.handleNotification("1170630456", "125");

        IssueInvoiceCommand command = issued();
        assertThat(command.idempotencyKey()).isEqualTo("mp-refund:125");
        assertThat(command.data().type()).isEqualTo(VoucherKind.CREDIT_NOTE_C);
        assertThat(command.data().associatedVouchers()).singleElement()
                .satisfies(voucher -> assertThat(voucher.number()).isEqualTo(9L));
    }

    @Test
    void theSyncInvoicesNewPaymentsOnceAndSkipsTheOnesBeforeConnecting() {
        when(connections.enabled()).thenReturn(List.of(connection(Settings.DEFAULT)));
        SellerPayment link = new SellerPayment("200", "1170630456", "approved", new BigDecimal("10"), "ARS", null,
                null, null, null, "Link de pago", List.of(), NOW.plusSeconds(60), null);
        SellerPayment old = new SellerPayment("199", "1170630456", "approved", new BigDecimal("10"), "ARS", null,
                null, null, null, "Anterior", List.of(), NOW.minusSeconds(3600), null);
        SellerPayment pending = new SellerPayment("201", "1170630456", "pending", new BigDecimal("10"), "ARS", null,
                null, null, null, "Pendiente", List.of(), NOW.plusSeconds(60), null);
        // Something the seller bought: the search returns it without a collector, and it is not a sale
        SellerPayment bought = new SellerPayment("202", null, "approved", new BigDecimal("3000"), "ARS", "CUIT",
                "20458475971", null, null, "Kiosco", List.of(), NOW.plusSeconds(60), null);
        // And one the account paid to itself
        SellerPayment own = new SellerPayment("203", "1170630456", "approved", new BigDecimal("5"), "ARS", null,
                null, null, null, "Propio", List.of(), NOW.plusSeconds(60), null, null, "1170630456");
        when(provider.recentPayments("APP_USR-access", ConnectPaymentsService.SYNC_HOURS))
                .thenReturn(List.of(link, old, pending, bought, own));

        service.syncRecentPayments();

        assertThat(issued().idempotencyKey()).isEqualTo("mp:200");
        // Already invoiced: the next pass does not issue again
        when(invoices.findByIdempotencyKey(new TenantContext(SESSION.tenantId(), Environment.LIVE), "mp:200"))
                .thenReturn(Optional.of(new Invoice(UUID.randomUUID(), InvoiceStatus.AUTHORIZED, 1,
                        VoucherKind.INVOICE_C, 1L, "1", LocalDate.of(2026, 11, 20), List.of(), List.of())));
        service.syncRecentPayments();
        verify(issue, org.mockito.Mockito.times(1)).issue(any(), any());
    }

    @Test
    void fiskitPlanPaymentsAreLeftToThePlatformInvoicing() {
        for (String reference : List.of("sub:9fdf051e-e0f1-4d50-abd6-40c625214247:PRO", "overage:abc:2026-10")) {
            SellerPayment plan = new SellerPayment("400", "1170630456", "approved", new BigDecimal("30000"), "ARS",
                    "DNI", "30111222", null, null, "FisKit Pro", List.of(), null, "regular_payment", reference, null);
            when(provider.payment("APP_USR-access", "400")).thenReturn(Optional.of(plan));
            connected(Settings.DEFAULT);

            service.handleNotification("1170630456", "400");
        }
        verify(issue, never()).issue(any(), any());
    }

    @Test
    void transfersBetweenPeopleAreSkippedUnlessTheCompanyWantsThem() {
        SellerPayment transfer = new SellerPayment("300", "1170630456", "approved", new BigDecimal("10"), "ARS", null,
                null, null, null, null, List.of(), null, "money_transfer");
        when(provider.payment("APP_USR-access", "300")).thenReturn(Optional.of(transfer));

        connected(Settings.DEFAULT);
        service.handleNotification("1170630456", "300");
        verify(issue, never()).issue(any(), any());

        connected(new Settings(VoucherKind.INVOICE_C, null, InvoiceConcept.PRODUCTS, true, false));
        service.handleNotification("1170630456", "300");
        assertThat(issued().idempotencyKey()).isEqualTo("mp:300");
    }

    @Test
    void paymentsOfAnotherAccountOrOfADisabledConnectionAreIgnored() {
        connected(Settings.DEFAULT);
        when(provider.payment("APP_USR-access", "126")).thenReturn(Optional.of(new SellerPayment("126", "999",
                "approved", new BigDecimal("10"), "ARS", null, null, null, null, null, List.of(), null, null)));
        service.handleNotification("1170630456", "126");

        connected(new Settings(VoucherKind.INVOICE_C, null, InvoiceConcept.PRODUCTS, false, true));
        service.handleNotification("1170630456", "127");

        verify(issue, never()).issue(any(), any());
    }

    private void connected(Settings options) {
        when(connections.findByAccount("1170630456")).thenReturn(Optional.of(connection(options)));
    }

    private static Connection connection(Settings options) {
        return new Connection(SESSION.tenantId(), "1170630456", Environment.LIVE, TOKENS, options, NOW);
    }

    private static SellerPayment payment(String status, String documentType, String document, List<Item> items) {
        return new SellerPayment("123", "1170630456", status, new BigDecimal("1500"), "ARS", documentType, document,
                "juan@example.com", "Juan Pérez", "Compra", items, null, null);
    }

    private IssueInvoiceCommand issued() {
        ArgumentCaptor<IssueInvoiceCommand> command = ArgumentCaptor.forClass(IssueInvoiceCommand.class);
        verify(issue).issue(eq(new TenantContext(SESSION.tenantId(), Environment.LIVE)), command.capture());
        return command.getValue();
    }

    private static String stateOf(String url) {
        String query = URI.create(url).getQuery();
        return query.substring("state=".length(), query.indexOf("&code_challenge="));
    }

    private static String challengeOf(String url) {
        String query = URI.create(url).getQuery();
        return query.substring(query.indexOf("&code_challenge=") + "&code_challenge=".length());
    }
}
