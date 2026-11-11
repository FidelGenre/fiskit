package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
import com.invoicing.application.port.out.PaymentConnectionRepository.Connection;
import com.invoicing.application.port.out.PaymentConnectionRepository.Settings;
import com.invoicing.application.port.out.SellerPaymentsPort.Item;
import com.invoicing.application.port.out.SellerPaymentsPort.SellerPaymentsException;
import com.invoicing.application.port.out.SellerPaymentsPort.Tokens;
import com.invoicing.application.port.out.StoreConnectionRepository;
import com.invoicing.application.port.out.StoreOrdersPort;
import com.invoicing.application.port.out.StoreOrdersPort.StoreOrder;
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

class ConnectStoreServiceTest {

    private static final DashboardSession SESSION = new DashboardSession(UUID.randomUUID(), UUID.randomUUID());
    private static final Instant NOW = Instant.parse("2026-11-11T15:00:00Z");
    private static final String STORE = "8501883";
    private static final Tokens TOKENS = new Tokens(STORE, "tn-access", null, null);
    private static final TenantContext LIVE = new TenantContext(SESSION.tenantId(), Environment.LIVE);

    private final StoreOrdersPort store = mock(StoreOrdersPort.class);
    private final StoreConnectionRepository connections = mock(StoreConnectionRepository.class);
    private final IssueInvoiceUseCase issue = mock(IssueInvoiceUseCase.class);
    private final InvoiceRepository invoices = mock(InvoiceRepository.class);
    private final AuthoritySettingsRepository settings = mock(AuthoritySettingsRepository.class);
    private final LookupTaxpayerUseCase taxpayers = mock(LookupTaxpayerUseCase.class);
    private final ConnectStoreService service = new ConnectStoreService(store, connections, issue, invoices, settings,
            taxpayers, Clock.fixed(NOW, ZoneOffset.UTC), "state-key".getBytes());

    @BeforeEach
    void prepare() {
        when(store.available()).thenReturn(true);
        when(store.installUrl(any())).thenAnswer(call -> "https://www.tiendanube.com/apps/51692/authorize?state="
                + call.getArgument(0));
        when(settings.defaultPointOfSale(SESSION.tenantId(), Environment.LIVE)).thenReturn(Optional.of(1));
        when(issue.issue(any(), any())).thenReturn(new IssueResult(UUID.randomUUID(), InvoiceStatus.AUTHORIZED, 1,
                VoucherKind.INVOICE_C, 5L, "1", LocalDate.of(2026, 11, 21), List.of(), List.of()));
    }

    @Test
    void theSignedStateConnectsOnlyTheCompanyThatStartedItAndSubscribesTheStore() {
        String state = URI.create(service.installUrl(SESSION, Environment.LIVE)).getQuery().substring("state=".length());
        when(store.exchange("CODE")).thenReturn(TOKENS);
        when(connections.find(SESSION.tenantId())).thenReturn(Optional.of(connection(Settings.DEFAULT)));

        service.connect(SESSION, "CODE", state);

        verify(connections).save(SESSION.tenantId(), Environment.LIVE, TOKENS);
        verify(store).subscribe("tn-access", STORE);
        DashboardSession other = new DashboardSession(UUID.randomUUID(), UUID.randomUUID());
        assertThatThrownBy(() -> service.connect(other, "CODE", state)).isInstanceOf(InvalidDataException.class);
        assertThatThrownBy(() -> service.connect(SESSION, "CODE", state + "x")).isInstanceOf(InvalidDataException.class);
    }

    @Test
    void installedFromTheAppMarketItStartsInTestAndAStoreOfAnotherCompanyIsRefused() {
        when(store.exchange("CODE")).thenReturn(TOKENS);
        when(connections.find(SESSION.tenantId())).thenReturn(Optional.of(connection(Settings.DEFAULT)));

        service.connect(SESSION, "CODE", null);
        verify(connections).save(SESSION.tenantId(), Environment.TEST, TOKENS);

        when(connections.findByAccount(STORE)).thenReturn(Optional.of(new Connection(UUID.randomUUID(), STORE,
                Environment.LIVE, TOKENS, Settings.DEFAULT, NOW)));
        assertThatThrownBy(() -> service.connect(SESSION, "CODE", null)).isInstanceOf(InvalidDataException.class);
    }

    @Test
    void aCodeTiendanubeRejectsIsAClearErrorAndNothingIsSaved() {
        when(store.exchange("USED")).thenThrow(new SellerPaymentsException("Tiendanube rejected the code", false, null));

        assertThatThrownBy(() -> service.connect(SESSION, "USED", null))
                .isInstanceOfSatisfying(InvalidDataException.class,
                        e -> assertThat(e.text().key()).isEqualTo("store.codeRejected"));
        verify(connections, never()).save(any(), any(), any());
    }

    @Test
    void aFailedSubscriptionStillConnectsTheStore() {
        when(store.exchange("CODE")).thenReturn(TOKENS);
        when(connections.find(SESSION.tenantId())).thenReturn(Optional.of(connection(Settings.DEFAULT)));
        doThrow(new RuntimeException("Tiendanube answered 500")).when(store).subscribe(any(), any());

        assertThat(service.connect(SESSION, "CODE", null).accountId()).isEqualTo(STORE);
    }

    @Test
    void aPaidOrderBecomesAnInvoiceCToTheIdentifiedBuyer() {
        connected(Settings.DEFAULT);
        when(store.order("tn-access", STORE, "77")).thenReturn(Optional.of(order("77", "paid", "dni", "30111222",
                List.of(new Item("Remera", new BigDecimal("2"), new BigDecimal("750"))))));

        service.handleOrder(STORE, "77");

        IssueInvoiceCommand command = issued();
        assertThat(command.idempotencyKey()).isEqualTo("tn:8501883:77");
        assertThat(command.data().type()).isEqualTo(VoucherKind.INVOICE_C);
        assertThat(command.data().amounts().total()).isEqualByComparingTo("1500");
        assertThat(command.data().receiver()).isEqualTo(new Receiver(DocumentKind.DNI, 30111222, 5));
        assertThat(command.details().receiverEmail()).isEqualTo("juan@example.com");
        assertThat(command.details().items()).singleElement()
                .satisfies(item -> assertThat(item.description()).isEqualTo("Remera"));
    }

    @Test
    void aVatRegisteredIssuerGivesFacturaAToARegisteredBuyerAndBToTheRest() {
        connected(new Settings(VoucherKind.INVOICE_B, VatRateKind.VAT_21, InvoiceConcept.PRODUCTS, true, true));
        when(taxpayers.find(30712345671L)).thenReturn(Optional.of(new Taxpayer(30712345671L, "ACME", true, true,
                Taxpayer.VatCondition.REGISTERED, null, null)));
        when(store.order("tn-access", STORE, "78")).thenReturn(Optional.of(new StoreOrder("78", "101", "paid",
                new BigDecimal("1210"), "ARS", "cuit", "30-71234567-1", null, "ACME SA", List.of(), NOW)));
        when(store.order("tn-access", STORE, "79")).thenReturn(Optional.of(new StoreOrder("79", "102", "paid",
                new BigDecimal("1210"), "ARS", null, null, null, null, List.of(), NOW)));

        service.handleOrder(STORE, "78");
        service.handleOrder(STORE, "79");

        ArgumentCaptor<IssueInvoiceCommand> commands = ArgumentCaptor.forClass(IssueInvoiceCommand.class);
        verify(issue, times(2)).issue(eq(LIVE), commands.capture());
        InvoiceData toCompany = commands.getAllValues().get(0).data();
        assertThat(toCompany.type()).isEqualTo(VoucherKind.INVOICE_A);
        assertThat(toCompany.receiver()).isEqualTo(new Receiver(DocumentKind.CUIT, 30712345671L, 1));
        assertThat(toCompany.amounts().net()).isEqualByComparingTo("1000");
        assertThat(toCompany.amounts().vat()).isEqualByComparingTo("210");
        InvoiceData toConsumer = commands.getAllValues().get(1).data();
        assertThat(toConsumer.type()).isEqualTo(VoucherKind.INVOICE_B);
        assertThat(toConsumer.receiver().documentType()).isEqualTo(DocumentKind.FINAL_CONSUMER);
    }

    @Test
    void aRefundedOrderIssuesTheCreditNoteOfItsInvoiceOnce() {
        connected(Settings.DEFAULT);
        Invoice original = new Invoice(UUID.randomUUID(), InvoiceStatus.AUTHORIZED, 1, VoucherKind.INVOICE_C, 9L, "1",
                LocalDate.of(2026, 11, 21), List.of(), List.of());
        InvoiceData data = new InvoiceData(1, VoucherKind.INVOICE_C, InvoiceConcept.PRODUCTS, LocalDate.of(2026, 11, 10),
                new Receiver(DocumentKind.FINAL_CONSUMER, 0, 5),
                new Amounts(new BigDecimal("1500"), null, new BigDecimal("1500"), null, null, null), List.of(), null,
                null, List.of());
        when(invoices.findByIdempotencyKey(LIVE, "tn:8501883:80")).thenReturn(Optional.of(original));
        when(invoices.findStored(LIVE, original.id()))
                .thenReturn(Optional.of(new InvoiceRepository.StoredInvoice(original, UUID.randomUUID(), data, null)));
        when(store.order("tn-access", STORE, "80")).thenReturn(Optional.of(order("80", "refunded", null, null, List.of())));

        service.handleOrder(STORE, "80");

        IssueInvoiceCommand command = issued();
        assertThat(command.idempotencyKey()).isEqualTo("tn-refund:8501883:80");
        assertThat(command.data().type()).isEqualTo(VoucherKind.CREDIT_NOTE_C);
        assertThat(command.data().associatedVouchers()).singleElement()
                .satisfies(voucher -> assertThat(voucher.number()).isEqualTo(9L));
    }

    @Test
    void aCancelledOrderStillMarkedPaidIsCreditedAndNeverInvoiced() {
        connected(Settings.DEFAULT);
        Invoice original = new Invoice(UUID.randomUUID(), InvoiceStatus.AUTHORIZED, 1, VoucherKind.INVOICE_C, 6L, "1",
                LocalDate.of(2026, 11, 21), List.of(), List.of());
        InvoiceData data = new InvoiceData(1, VoucherKind.INVOICE_C, InvoiceConcept.PRODUCTS, LocalDate.of(2026, 11, 11),
                new Receiver(DocumentKind.DNI, 30111222, 5),
                new Amounts(new BigDecimal("1000"), null, new BigDecimal("1000"), null, null, null), List.of(), null,
                null, List.of());
        when(invoices.findByIdempotencyKey(LIVE, "tn:8501883:81")).thenReturn(Optional.of(original));
        when(invoices.findStored(LIVE, original.id()))
                .thenReturn(Optional.of(new InvoiceRepository.StoredInvoice(original, UUID.randomUUID(), data, null)));
        when(store.order("tn-access", STORE, "81")).thenReturn(Optional.of(cancelled("81")));
        when(store.order("tn-access", STORE, "82")).thenReturn(Optional.of(cancelled("82")));

        service.handleOrder(STORE, "81");
        IssueInvoiceCommand command = issued();
        assertThat(command.idempotencyKey()).isEqualTo("tn-refund:8501883:81");
        assertThat(command.data().type()).isEqualTo(VoucherKind.CREDIT_NOTE_C);

        // Cancelled before it was ever invoiced: nothing to issue
        service.handleOrder(STORE, "82");
        verify(issue, times(1)).issue(any(), any());
    }

    private static StoreOrder cancelled(String id) {
        return new StoreOrder(id, "100", "paid", new BigDecimal("1000"), "ARS", "dni", "30111222", "juan@example.com",
                "Juan Prueba", List.of(), NOW.plusSeconds(30), true);
    }

    @Test
    void theSyncInvoicesEachPaidOrderOnceAndSkipsTheOnesBeforeConnecting() {
        when(connections.enabled()).thenReturn(List.of(connection(Settings.DEFAULT)));
        StoreOrder recent = new StoreOrder("90", "120", "paid", new BigDecimal("10"), "ARS", null, null, null, null,
                List.of(), NOW.plusSeconds(60));
        StoreOrder old = new StoreOrder("89", "119", "paid", new BigDecimal("10"), "ARS", null, null, null, null,
                List.of(), NOW.minusSeconds(3600));
        when(store.recentOrders(eq("tn-access"), eq(STORE), eq("paid"), anyInt())).thenReturn(List.of(recent, old));

        service.syncRecentOrders();
        assertThat(issued().idempotencyKey()).isEqualTo("tn:8501883:90");

        when(invoices.findByIdempotencyKey(LIVE, "tn:8501883:90")).thenReturn(Optional.of(new Invoice(UUID.randomUUID(),
                InvoiceStatus.AUTHORIZED, 1, VoucherKind.INVOICE_C, 1L, "1", LocalDate.of(2026, 11, 21), List.of(),
                List.of())));
        service.syncRecentOrders();
        verify(issue, times(1)).issue(any(), any());
    }

    @Test
    void unpaidOrdersOtherCurrenciesAndDisabledConnectionsAreNotInvoiced() {
        connected(Settings.DEFAULT);
        when(store.order("tn-access", STORE, "91")).thenReturn(Optional.of(order("91", "pending", null, null, List.of())));
        when(store.order("tn-access", STORE, "92")).thenReturn(Optional.of(new StoreOrder("92", "121", "paid",
                new BigDecimal("10"), "USD", null, null, null, null, List.of(), NOW)));
        service.handleOrder(STORE, "91");
        service.handleOrder(STORE, "92");

        connected(new Settings(VoucherKind.INVOICE_C, null, InvoiceConcept.PRODUCTS, false, true));
        service.handleOrder(STORE, "93");

        verify(issue, never()).issue(any(), any());
    }

    @Test
    void uninstallingForgetsTheStore() {
        connected(Settings.DEFAULT);
        service.forget(STORE);
        verify(connections).delete(SESSION.tenantId());
    }

    private void connected(Settings options) {
        when(connections.findByAccount(STORE)).thenReturn(Optional.of(connection(options)));
    }

    private static Connection connection(Settings options) {
        return new Connection(SESSION.tenantId(), STORE, Environment.LIVE, TOKENS, options, NOW);
    }

    private static StoreOrder order(String id, String status, String documentType, String document, List<Item> items) {
        return new StoreOrder(id, "100", status, new BigDecimal("1500"), "ARS", documentType, document,
                "juan@example.com", "Juan Pérez", items, NOW.plusSeconds(30));
    }

    private IssueInvoiceCommand issued() {
        ArgumentCaptor<IssueInvoiceCommand> command = ArgumentCaptor.forClass(IssueInvoiceCommand.class);
        verify(issue).issue(eq(LIVE), command.capture());
        return command.getValue();
    }
}
