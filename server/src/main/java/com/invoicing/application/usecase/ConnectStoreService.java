package com.invoicing.application.usecase;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.ConnectPaymentsUseCase.Status;
import com.invoicing.application.port.in.ConnectStoreUseCase;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.IssueInvoiceUseCase;
import com.invoicing.application.port.in.IssueResult;
import com.invoicing.application.port.in.LookupTaxpayerUseCase;
import com.invoicing.application.port.in.ResourceNotFoundException;
import com.invoicing.application.port.out.AuthoritySettingsRepository;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.InvoiceRepository.StoredInvoice;
import com.invoicing.application.port.out.PaymentConnectionRepository.Connection;
import com.invoicing.application.port.out.PaymentConnectionRepository.Settings;
import com.invoicing.application.port.out.SellerPaymentsPort.SellerPaymentsException;
import com.invoicing.application.port.out.SellerPaymentsPort.Tokens;
import com.invoicing.application.port.out.StoreConnectionRepository;
import com.invoicing.application.port.out.StoreOrdersPort;
import com.invoicing.application.port.out.StoreOrdersPort.StoreOrder;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.Amounts;
import com.invoicing.domain.invoice.AssociatedVoucher;
import com.invoicing.domain.invoice.Cuit;
import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.InvoiceConcept;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.PrintDetails;
import com.invoicing.domain.invoice.Receiver;
import com.invoicing.domain.invoice.ServicePeriod;
import com.invoicing.domain.invoice.Taxpayer;
import com.invoicing.domain.invoice.VatLine;
import com.invoicing.domain.invoice.VatRateKind;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.domain.message.Message;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Invoices the orders of the companies' online stores. Each order has a fixed idempotency key, so the
 * notification, its retries and the periodic sync can all run for the same order and only one invoice
 * comes out.
 *
 * <p>Voucher type: with Factura C the company is a monotributista. With Factura B it is VAT-registered,
 * and a buyer whose CUIT the registry shows as VAT-registered gets a Factura A instead.
 */
public class ConnectStoreService implements ConnectStoreUseCase {

    static final String INVOICE_KEY = "tn:";
    static final String REFUND_KEY = "tn-refund:";
    /** How far back each sync looks; overlapping passes are harmless thanks to the idempotency keys. */
    static final int SYNC_HOURS = 6;
    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    /** Final consumer (RG 5616). */
    private static final int FINAL_CONSUMER = 5;
    private static final Logger log = LoggerFactory.getLogger(ConnectStoreService.class);

    private final StoreOrdersPort store;
    private final StoreConnectionRepository connections;
    private final IssueInvoiceUseCase issue;
    private final InvoiceRepository invoices;
    private final AuthoritySettingsRepository settings;
    private final LookupTaxpayerUseCase taxpayers;
    private final Clock clock;
    private final SignedState states;

    /** @param stateKey secret that signs the OAuth state, so a redirect cannot connect another company */
    public ConnectStoreService(StoreOrdersPort store, StoreConnectionRepository connections, IssueInvoiceUseCase issue,
            InvoiceRepository invoices, AuthoritySettingsRepository settings, LookupTaxpayerUseCase taxpayers,
            Clock clock, byte[] stateKey) {
        this.store = store;
        this.connections = connections;
        this.issue = issue;
        this.invoices = invoices;
        this.settings = settings;
        this.taxpayers = taxpayers;
        this.clock = clock;
        this.states = new SignedState(stateKey, clock);
    }

    @Override
    public boolean available() {
        return store.available();
    }

    @Override
    public String installUrl(DashboardSession session, Environment environment) {
        if (!store.available()) {
            throw new ResourceNotFoundException(Message.of("store.unavailable"));
        }
        return store.installUrl(states.create(session.tenantId(), environment));
    }

    @Override
    public Status connect(DashboardSession session, String code, String state) {
        if (!store.available()) {
            throw new ResourceNotFoundException(Message.of("store.unavailable"));
        }
        // Installed from the app market there is no state: start in test until the company decides
        Environment environment = state == null || state.isBlank() ? Environment.TEST
                : states.verify(session.tenantId(), state);
        if (code == null || code.isBlank()) {
            throw new InvalidDataException("code", Message.of("field.required", "code"));
        }
        Tokens tokens;
        try {
            tokens = store.exchange(code.strip());
        } catch (SellerPaymentsException e) {
            log.warn("Could not finish the Tiendanube installation: {}", e.getMessage());
            throw new InvalidDataException("code", Message.of("store.codeRejected"));
        }
        connections.findByAccount(tokens.accountId())
                .filter(other -> !other.tenantId().equals(session.tenantId()))
                .ifPresent(other -> {
                    throw new InvalidDataException("code", Message.of("store.accountTaken"));
                });
        connections.save(session.tenantId(), environment, tokens);
        try {
            store.subscribe(tokens.accessToken(), tokens.accountId());
        } catch (RuntimeException e) {
            // The periodic sync still finds the paid orders; only the instant notification is missing
            log.warn("Could not subscribe store {} to notifications: {}", tokens.accountId(), e.getMessage());
        }
        return status(session).orElseThrow();
    }

    @Override
    public Optional<Status> status(DashboardSession session) {
        return connections.find(session.tenantId())
                .map(c -> new Status(c.accountId(), c.environment(), c.settings(), c.connectedAt()));
    }

    @Override
    public Status updateSettings(DashboardSession session, Environment environment, Settings requested) {
        if (connections.find(session.tenantId()).isEmpty()) {
            throw new ResourceNotFoundException(Message.of("store.notConnected"));
        }
        if (requested.type() != VoucherKind.INVOICE_B && requested.type() != VoucherKind.INVOICE_C) {
            throw new InvalidDataException("voucher_type", Message.of("payments.voucherType"));
        }
        Settings clean = new Settings(requested.type(),
                requested.type() == VoucherKind.INVOICE_B
                        ? (requested.vatRate() == null ? VatRateKind.VAT_21 : requested.vatRate()) : null,
                requested.concept() == null ? InvoiceConcept.PRODUCTS : requested.concept(), requested.enabled(), true);
        connections.updateSettings(session.tenantId(), environment, clean);
        return status(session).orElseThrow();
    }

    @Override
    public void disconnect(DashboardSession session) {
        connections.delete(session.tenantId());
    }

    @Override
    public boolean authentic(byte[] body, String signature) {
        return store.validSignature(body, signature);
    }

    @Override
    public void forget(String storeId) {
        connections.findByAccount(storeId).ifPresent(connection -> {
            connections.delete(connection.tenantId());
            log.info("Store {} of tenant {} uninstalled the app", storeId, connection.tenantId());
        });
    }

    @Override
    public void handleOrder(String storeId, String orderId) {
        if (storeId == null || orderId == null) {
            return;
        }
        Optional<Connection> found = connections.findByAccount(storeId);
        if (found.isEmpty() || !found.get().settings().enabled()) {
            return;
        }
        Connection connection = found.get();
        store.order(connection.tokens().accessToken(), storeId, orderId).ifPresent(order -> process(connection, order));
    }

    @Override
    public void syncRecentOrders() {
        for (Connection connection : connections.enabled()) {
            try {
                String token = connection.tokens().accessToken();
                for (String status : List.of("paid", "refunded", "voided")) {
                    for (StoreOrder order : store.recentOrders(token, connection.accountId(), status, SYNC_HOURS)) {
                        process(connection, order);
                    }
                }
            } catch (RuntimeException e) {
                log.warn("Could not read the orders of store {}: {}", connection.accountId(), e.getMessage());
            }
        }
    }

    private void process(Connection connection, StoreOrder order) {
        // Only what was paid after connecting: older sales were invoiced some other way
        if (order.paidAt() != null && order.paidAt().isBefore(connection.connectedAt())) {
            return;
        }
        TenantContext context = new TenantContext(connection.tenantId(), connection.environment());
        String invoiceKey = INVOICE_KEY + connection.accountId() + ":" + order.id();
        if (order.paid() && invoices.findByIdempotencyKey(context, invoiceKey).isEmpty()) {
            invoice(connection, order, invoiceKey);
        } else if (order.undone()) {
            String refundKey = REFUND_KEY + connection.accountId() + ":" + order.id();
            if (invoices.findByIdempotencyKey(context, refundKey).isEmpty()) {
                creditNote(context, invoiceKey, refundKey);
            }
        }
    }

    private void invoice(Connection connection, StoreOrder order, String key) {
        TenantContext context = new TenantContext(connection.tenantId(), connection.environment());
        if (order.currency() != null && !"ARS".equals(order.currency())) {
            log.warn("Order {} of store {} in {} is not invoiced: only pesos", order.id(), connection.accountId(),
                    order.currency());
            return;
        }
        if (order.total() == null || order.total().signum() <= 0) {
            return;
        }
        Optional<Integer> pointOfSale = settings.defaultPointOfSale(connection.tenantId(), connection.environment());
        if (pointOfSale.isEmpty()) {
            log.warn("Order {} of store {} is not invoiced: no default point of sale", order.id(), connection.accountId());
            return;
        }
        Settings options = connection.settings();
        Receiver receiver = receiver(order);
        VoucherKind type = options.type() == VoucherKind.INVOICE_B && receiver.vatConditionId() == 1
                ? VoucherKind.INVOICE_A : options.type();
        LocalDate today = LocalDate.now(clock.withZone(ARGENTINA));
        BigDecimal total = order.total().setScale(2, RoundingMode.HALF_UP);
        Amounts amounts;
        List<VatLine> vat = List.of();
        if (type == VoucherKind.INVOICE_C) {
            amounts = new Amounts(total, null, total, null, null, null);
        } else {
            VatRateKind rate = options.vatRate() == null ? VatRateKind.VAT_21 : options.vatRate();
            BigDecimal net = total.multiply(HUNDRED).divide(HUNDRED.add(rate.percentage()), 2, RoundingMode.HALF_UP);
            amounts = new Amounts(total, null, net, null, null, total.subtract(net));
            vat = List.of(new VatLine(rate, net, total.subtract(net)));
        }
        InvoiceData data = new InvoiceData(pointOfSale.get(), type, options.concept(), today, receiver, amounts, vat,
                options.concept().includesServices() ? new ServicePeriod(today, today, today) : null, null, List.of());
        issueQuietly(context, key, data, details(order, total));
    }

    private void creditNote(TenantContext context, String invoiceKey, String refundKey) {
        Optional<Invoice> original = invoices.findByIdempotencyKey(context, invoiceKey)
                .filter(invoice -> invoice.status() == InvoiceStatus.AUTHORIZED);
        if (original.isEmpty()) {
            return;
        }
        StoredInvoice stored = invoices.findStored(context, original.get().id()).orElseThrow();
        InvoiceData invoiced = stored.data();
        VoucherKind type = switch (invoiced.type()) {
            case INVOICE_A -> VoucherKind.CREDIT_NOTE_A;
            case INVOICE_B -> VoucherKind.CREDIT_NOTE_B;
            default -> VoucherKind.CREDIT_NOTE_C;
        };
        LocalDate today = LocalDate.now(clock.withZone(ARGENTINA));
        InvoiceData data = new InvoiceData(invoiced.pointOfSale(), type, invoiced.concept(), today, invoiced.receiver(),
                invoiced.amounts(), invoiced.vatBreakdown(),
                invoiced.concept().includesServices() ? new ServicePeriod(today, today, today) : null, null,
                List.of(new AssociatedVoucher(invoiced.type(), original.get().pointOfSale(), original.get().number(),
                        null, invoiced.date())));
        issueQuietly(context, refundKey, data, stored.details());
    }

    private void issueQuietly(TenantContext context, String key, InvoiceData data, PrintDetails details) {
        try {
            IssueResult result = issue.issue(context, new IssueInvoiceCommand(key, data, details));
            log.info("{} of tenant {}: {} {}", key, context.tenantId(), result.status(), result.number());
        } catch (RuntimeException e) {
            // The company sees it in its logs; the next notification or sync tries again with the same key
            log.warn("Could not issue {} for tenant {}: {}", key, context.tenantId(), e.getMessage());
        }
    }

    /**
     * The buyer if identified: a DNI as a final consumer; a CUIT with its condition from the registry. When
     * the registry cannot be read, the buyer is invoiced as an unidentified consumer.
     */
    private Receiver receiver(StoreOrder order) {
        Receiver anonymous = new Receiver(DocumentKind.FINAL_CONSUMER, 0, FINAL_CONSUMER);
        String digits = order.documentNumber() == null ? "" : order.documentNumber().replaceAll("\\D", "");
        if (digits.isEmpty() || digits.length() > 11) {
            return anonymous;
        }
        long number = Long.parseLong(digits);
        String kind = order.documentType() == null ? "" : order.documentType().toLowerCase(Locale.ROOT);
        boolean cuit = digits.length() == 11 && Cuit.isValid(number);
        if (!cuit && (kind.isEmpty() || kind.equals("dni")) && number >= 1_000_000 && number <= 99_999_999) {
            return new Receiver(DocumentKind.DNI, number, FINAL_CONSUMER);
        }
        if (!cuit) {
            return anonymous;
        }
        try {
            Optional<Taxpayer> taxpayer = taxpayers.find(number);
            if (taxpayer.isEmpty()) {
                return anonymous;
            }
            // With its real condition: a Factura C can go to anyone, and for B the caller turns it into an A
            return new Receiver(DocumentKind.CUIT, number, taxpayer.get().vatCondition().receiverConditionId());
        } catch (RuntimeException e) {
            return anonymous;
        }
    }

    private static PrintDetails details(StoreOrder order, BigDecimal total) {
        List<PrintDetails.LineItem> items = order.items() == null ? List.of() : order.items().stream()
                .filter(item -> item.title() != null && item.unitPrice() != null)
                .map(item -> new PrintDetails.LineItem(item.title(),
                        item.quantity() == null ? BigDecimal.ONE : item.quantity(), item.unitPrice()))
                .toList();
        BigDecimal sum = items.stream().map(PrintDetails.LineItem::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (items.isEmpty() || sum.compareTo(total) != 0) {
            // Shipping or discounts make the lines differ from the paid total: one line with the total
            items = List.of(new PrintDetails.LineItem("Pedido #" + order.number(), BigDecimal.ONE, total));
        }
        return new PrintDetails(order.name(), null, order.email(), items, "Pedido #" + order.number() + " de Tiendanube");
    }
}
