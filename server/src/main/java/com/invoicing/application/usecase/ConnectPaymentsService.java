package com.invoicing.application.usecase;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.ConnectPaymentsUseCase;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.IssueInvoiceUseCase;
import com.invoicing.application.port.in.IssueResult;
import com.invoicing.application.port.in.LookupTaxpayerUseCase;
import com.invoicing.application.port.in.ResourceNotFoundException;
import com.invoicing.application.port.out.AuthoritySettingsRepository;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.InvoiceRepository.StoredInvoice;
import com.invoicing.application.port.out.PaymentConnectionRepository;
import com.invoicing.application.port.out.PaymentConnectionRepository.Connection;
import com.invoicing.application.port.out.PaymentConnectionRepository.Settings;
import com.invoicing.application.port.out.SellerPaymentsPort;
import com.invoicing.application.port.out.SellerPaymentsPort.SellerPayment;
import com.invoicing.application.port.out.SellerPaymentsPort.Tokens;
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
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ConnectPaymentsService implements ConnectPaymentsUseCase {

    static final String INVOICE_KEY = "mp:";
    static final String REFUND_KEY = "mp-refund:";
    /** How far back each pass looks; overlapping passes are harmless thanks to the idempotency keys. */
    static final int SYNC_HOURS = 6;
    private static final Duration STATE_LIFETIME = Duration.ofMinutes(15);
    private static final Duration REFRESH_BEFORE = Duration.ofDays(7);
    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    /** Final consumer (RG 5616). */
    private static final int FINAL_CONSUMER = 5;
    private static final Logger log = LoggerFactory.getLogger(ConnectPaymentsService.class);

    private final SellerPaymentsPort provider;
    private final PaymentConnectionRepository connections;
    private final IssueInvoiceUseCase issue;
    private final InvoiceRepository invoices;
    private final AuthoritySettingsRepository settings;
    private final LookupTaxpayerUseCase taxpayers;
    private final Clock clock;
    private final byte[] stateKey;

    /** @param stateKey secret that signs the OAuth state, so a redirect cannot connect another company */
    public ConnectPaymentsService(SellerPaymentsPort provider, PaymentConnectionRepository connections,
            IssueInvoiceUseCase issue, InvoiceRepository invoices, AuthoritySettingsRepository settings,
            LookupTaxpayerUseCase taxpayers, Clock clock, byte[] stateKey) {
        this.provider = provider;
        this.connections = connections;
        this.issue = issue;
        this.invoices = invoices;
        this.settings = settings;
        this.taxpayers = taxpayers;
        this.clock = clock;
        this.stateKey = stateKey.clone();
    }

    @Override
    public boolean available() {
        return provider.available();
    }

    @Override
    public String authorizationUrl(DashboardSession session, Environment environment) {
        if (!provider.available()) {
            throw new ResourceNotFoundException(Message.of("payments.unavailable"));
        }
        String payload = session.tenantId() + ":" + environment.name() + ":"
                + clock.instant().plus(STATE_LIFETIME).getEpochSecond();
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String state = encoded + "." + sign(encoded);
        return provider.authorizationUrl(state, challenge(verifier(state)));
    }

    /**
     * The PKCE verifier, derived from the signed state with the server key: nothing to store between the
     * redirect and the callback, and nobody without the key can compute it.
     */
    private String verifier(String state) {
        return sign("pkce:" + state);
    }

    static String challenge(String verifier) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public Status connect(DashboardSession session, String code, String state) {
        Environment environment = verifyState(session, state);
        if (code == null || code.isBlank()) {
            throw new InvalidDataException("code", Message.of("field.required", "code"));
        }
        Tokens tokens = provider.exchange(code.strip(), verifier(state));
        connections.findByAccount(tokens.accountId())
                .filter(other -> !other.tenantId().equals(session.tenantId()))
                .ifPresent(other -> {
                    throw new InvalidDataException("state", Message.of("payments.accountTaken"));
                });
        connections.save(session.tenantId(), environment, tokens);
        return status(session).orElseThrow();
    }

    @Override
    public Optional<Status> status(DashboardSession session) {
        return connections.find(session.tenantId()).map(c -> new Status(c.accountId(), c.environment(), c.settings(),
                c.connectedAt()));
    }

    @Override
    public Status updateSettings(DashboardSession session, Environment environment, Settings requested) {
        if (connections.find(session.tenantId()).isEmpty()) {
            throw new ResourceNotFoundException(Message.of("payments.notConnected"));
        }
        if (requested.type() != VoucherKind.INVOICE_B && requested.type() != VoucherKind.INVOICE_C) {
            throw new InvalidDataException("voucher_type", Message.of("payments.voucherType"));
        }
        Settings clean = new Settings(requested.type(),
                requested.type() == VoucherKind.INVOICE_B
                        ? (requested.vatRate() == null ? VatRateKind.VAT_21 : requested.vatRate()) : null,
                requested.concept() == null ? InvoiceConcept.PRODUCTS : requested.concept(), requested.enabled(),
                requested.skipTransfers());
        connections.updateSettings(session.tenantId(), environment, clean);
        return status(session).orElseThrow();
    }

    @Override
    public void disconnect(DashboardSession session) {
        connections.delete(session.tenantId());
    }

    @Override
    public void handleNotification(String accountId, String paymentId) {
        if (accountId == null || paymentId == null) {
            return;
        }
        Optional<Connection> found = connections.findByAccount(accountId);
        if (found.isEmpty() || !found.get().settings().enabled()) {
            return;
        }
        Connection connection = found.get();
        Optional<SellerPayment> payment = provider.payment(accessToken(connection), paymentId);
        if (payment.isEmpty() || !receivedBy(payment.get(), accountId)) {
            return;
        }
        if (payment.get().approved()) {
            invoice(connection, payment.get());
        } else if (payment.get().refunded()) {
            creditNote(connection, payment.get());
        }
    }

    @Override
    public void syncRecentPayments() {
        for (Connection connection : connections.enabled()) {
            try {
                for (SellerPayment payment : provider.recentPayments(accessToken(connection), SYNC_HOURS)) {
                    // Only what was paid after connecting: older sales were invoiced some other way
                    if (payment.createdAt() != null && payment.createdAt().isBefore(connection.connectedAt())) {
                        continue;
                    }
                    if (!receivedBy(payment, connection.accountId())) {
                        continue;
                    }
                    TenantContext context = new TenantContext(connection.tenantId(), connection.environment());
                    if (payment.approved() && invoices.findByIdempotencyKey(context, INVOICE_KEY + payment.id()).isEmpty()) {
                        invoice(connection, payment);
                    } else if (payment.refunded()
                            && invoices.findByIdempotencyKey(context, REFUND_KEY + payment.id()).isEmpty()) {
                        creditNote(connection, payment);
                    }
                }
            } catch (RuntimeException e) {
                log.warn("Could not read the payments of tenant {}: {}", connection.tenantId(), e.getMessage());
            }
        }
    }

    /**
     * Only sales: payments the connected account received. The payment search also returns what the account
     * paid to others, sometimes without a collector, so a missing collector is never taken as a sale. A
     * payment the account made itself is not a sale either.
     */
    static boolean receivedBy(SellerPayment payment, String accountId) {
        return payment.collectorId() != null && payment.collectorId().equals(accountId)
                && !accountId.equals(payment.payerId());
    }

    private void invoice(Connection connection, SellerPayment payment) {
        if (payment.transfer() && connection.settings().skipTransfers()) {
            return;
        }
        if (payment.platformCharge()) {
            return;
        }
        TenantContext context = new TenantContext(connection.tenantId(), connection.environment());
        if (payment.currency() != null && !"ARS".equals(payment.currency())) {
            log.warn("Payment {} of tenant {} in {} is not invoiced: only pesos", payment.id(), connection.tenantId(),
                    payment.currency());
            return;
        }
        Optional<Integer> pointOfSale = settings.defaultPointOfSale(connection.tenantId(), connection.environment());
        if (pointOfSale.isEmpty()) {
            log.warn("Payment {} of tenant {} is not invoiced: no default point of sale", payment.id(),
                    connection.tenantId());
            return;
        }
        Settings options = connection.settings();
        LocalDate today = LocalDate.now(clock.withZone(ARGENTINA));
        BigDecimal total = payment.amount().setScale(2, RoundingMode.HALF_UP);
        Amounts amounts;
        List<VatLine> vat = List.of();
        if (options.type() == VoucherKind.INVOICE_B) {
            VatRateKind rate = options.vatRate() == null ? VatRateKind.VAT_21 : options.vatRate();
            BigDecimal net = total.multiply(HUNDRED).divide(HUNDRED.add(rate.percentage()), 2, RoundingMode.HALF_UP);
            amounts = new Amounts(total, null, net, null, null, total.subtract(net));
            vat = List.of(new VatLine(rate, net, total.subtract(net)));
        } else {
            amounts = new Amounts(total, null, total, null, null, null);
        }
        InvoiceData data = new InvoiceData(pointOfSale.get(), options.type(), options.concept(), today,
                receiver(payment, options.type()), amounts, vat,
                options.concept().includesServices() ? new ServicePeriod(today, today, today) : null, null, List.of());
        issueQuietly(context, INVOICE_KEY + payment.id(), data, details(payment, total));
    }

    private void creditNote(Connection connection, SellerPayment payment) {
        TenantContext context = new TenantContext(connection.tenantId(), connection.environment());
        Optional<Invoice> original = invoices.findByIdempotencyKey(context, INVOICE_KEY + payment.id())
                .filter(invoice -> invoice.status() == InvoiceStatus.AUTHORIZED);
        if (original.isEmpty()) {
            return;
        }
        StoredInvoice stored = invoices.findStored(context, original.get().id()).orElseThrow();
        InvoiceData invoiced = stored.data();
        VoucherKind type = invoiced.type() == VoucherKind.INVOICE_B ? VoucherKind.CREDIT_NOTE_B : VoucherKind.CREDIT_NOTE_C;
        LocalDate today = LocalDate.now(clock.withZone(ARGENTINA));
        InvoiceData data = new InvoiceData(invoiced.pointOfSale(), type, invoiced.concept(), today, invoiced.receiver(),
                invoiced.amounts(), invoiced.vatBreakdown(),
                invoiced.concept().includesServices() ? new ServicePeriod(today, today, today) : null, null,
                List.of(new AssociatedVoucher(invoiced.type(), original.get().pointOfSale(), original.get().number(),
                        null, invoiced.date())));
        issueQuietly(context, REFUND_KEY + payment.id(), data, stored.details());
    }

    private void issueQuietly(TenantContext context, String key, InvoiceData data, PrintDetails details) {
        try {
            IssueResult result = issue.issue(context, new IssueInvoiceCommand(key, data, details));
            log.info("{} of tenant {}: {} {}", key, context.tenantId(), result.status(), result.number());
        } catch (RuntimeException e) {
            // The company sees it in its logs; a repeated notification tries again with the same key
            log.warn("Could not issue {} for tenant {}: {}", key, context.tenantId(), e.getMessage());
        }
    }

    /**
     * The payer if identified: a DNI as a final consumer; a CUIT with its condition from the registry. A
     * VAT-registered company cannot receive an invoice B, so it is invoiced as an unidentified consumer.
     */
    private Receiver receiver(SellerPayment payment, VoucherKind type) {
        Receiver anonymous = new Receiver(DocumentKind.FINAL_CONSUMER, 0, FINAL_CONSUMER);
        String kind = payment.payerDocumentType() == null ? "" : payment.payerDocumentType().toUpperCase(java.util.Locale.ROOT);
        String digits = payment.payerDocumentNumber() == null ? "" : payment.payerDocumentNumber().replaceAll("\\D", "");
        if (digits.isEmpty() || digits.length() > 11) {
            return anonymous;
        }
        long number = Long.parseLong(digits);
        if (kind.equals("DNI") && number >= 1 && number <= 99_999_999) {
            return new Receiver(DocumentKind.DNI, number, FINAL_CONSUMER);
        }
        if ((kind.equals("CUIT") || kind.equals("CUIL")) && Cuit.isValid(number)) {
            try {
                Optional<Taxpayer> taxpayer = taxpayers.find(number);
                if (taxpayer.isEmpty()) {
                    return anonymous;
                }
                Taxpayer.VatCondition condition = taxpayer.get().vatCondition();
                if (type == VoucherKind.INVOICE_B && condition == Taxpayer.VatCondition.REGISTERED) {
                    return anonymous;
                }
                return new Receiver(DocumentKind.CUIT, number, condition.receiverConditionId());
            } catch (RuntimeException e) {
                return anonymous;
            }
        }
        return anonymous;
    }

    private static PrintDetails details(SellerPayment payment, BigDecimal total) {
        List<PrintDetails.LineItem> items = payment.items() == null ? List.of() : payment.items().stream()
                .filter(item -> item.title() != null && item.unitPrice() != null)
                .map(item -> new PrintDetails.LineItem(item.title(),
                        item.quantity() == null ? BigDecimal.ONE : item.quantity(), item.unitPrice()))
                .toList();
        BigDecimal sum = items.stream().map(PrintDetails.LineItem::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (items.isEmpty() || sum.compareTo(total) != 0) {
            // Shipping, discounts or fees make the lines differ from the paid total: one line with the total
            String title = payment.description() == null || payment.description().isBlank() ? "Venta"
                    : payment.description();
            items = List.of(new PrintDetails.LineItem(title, BigDecimal.ONE, total));
        }
        return new PrintDetails(payment.payerName(), null, payment.payerEmail(), items,
                "Pago de Mercado Pago " + payment.id());
    }

    /** The access token, refreshed when it is about to expire. */
    private String accessToken(Connection connection) {
        Tokens tokens = connection.tokens();
        if (tokens.expiresAt() != null && tokens.refreshToken() != null
                && clock.instant().plus(REFRESH_BEFORE).isAfter(tokens.expiresAt())) {
            Tokens fresh = provider.refresh(tokens.refreshToken());
            connections.updateTokens(connection.tenantId(), fresh);
            return fresh.accessToken();
        }
        return tokens.accessToken();
    }

    private Environment verifyState(DashboardSession session, String state) {
        InvalidDataException invalid = new InvalidDataException("state", Message.of("payments.stateInvalid"));
        if (state == null || !state.contains(".")) {
            throw invalid;
        }
        String encoded = state.substring(0, state.indexOf('.'));
        String signature = state.substring(state.indexOf('.') + 1);
        if (!MessageDigest.isEqual(sign(encoded).getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8))) {
            throw invalid;
        }
        String[] parts;
        try {
            parts = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8).split(":");
        } catch (IllegalArgumentException e) {
            throw invalid;
        }
        if (parts.length != 3 || !parts[0].equals(session.tenantId().toString())
                || Instant.ofEpochSecond(Long.parseLong(parts[2])).isBefore(clock.instant())) {
            throw invalid;
        }
        return Environment.valueOf(parts[1]);
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(stateKey, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
