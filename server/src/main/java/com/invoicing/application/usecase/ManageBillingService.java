package com.invoicing.application.usecase;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.BillingUnavailableException;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ManageBillingUseCase;
import com.invoicing.application.port.out.BillingRepository;
import com.invoicing.application.port.out.BillingRepository.OverageCharge;
import com.invoicing.application.port.out.BillingRepository.OverageStatus;
import com.invoicing.application.port.out.BillingRepository.Status;
import com.invoicing.application.port.out.EmailOutboxPort;
import com.invoicing.application.port.out.BillingRepository.SubscriptionRecord;
import com.invoicing.application.port.out.PaymentGatewayPort;
import com.invoicing.application.port.out.PaymentGatewayPort.Checkout;
import com.invoicing.application.port.out.PaymentGatewayPort.ProviderPayment;
import com.invoicing.application.port.out.PaymentGatewayPort.ProviderSubscription;
import com.invoicing.application.port.out.QuotaRepository;
import com.invoicing.application.port.out.UserRepository;
import com.invoicing.domain.billing.Plan;
import com.invoicing.domain.message.Message;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Paid plans with Mercado Pago subscriptions.
 *
 * <ul>
 *   <li>From the free plan: a monthly subscription; the plan changes when the payer authorizes it.
 *   <li>Up between paid plans: a one-time payment of the price difference for the days left in the paid
 *       period; when it is approved the plan changes at once and the subscription charges the new price
 *       from the next renewal.
 *   <li>Down, or cancelling: the paid period is kept and the change applies when it ends. No refunds.
 *   <li>If the provider pauses the subscription because charges keep failing, back to the free plan.
 *   <li>Extra invoices: when a month closes, the live invoices past the quota are charged with a one-time
 *       payment. If it is not paid in {@link #OVERAGE_DUE}, issuing stops at the quota until it is.
 * </ul>
 */
public class ManageBillingService implements ManageBillingUseCase {

    private static final Logger log = LoggerFactory.getLogger(ManageBillingService.class);
    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    /** Below this, an upgrade is applied without charging: a payment for a few pesos is not worth it. */
    static final BigDecimal MINIMUM_CHARGE = new BigDecimal("100");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String SUBSCRIPTION_PREFIX = "sub:";
    private static final String UPGRADE_PREFIX = "upgrade:";
    private static final String OVERAGE_PREFIX = "overage:";
    /** Time to pay the extra invoices before issuing stops at the quota. */
    static final Duration OVERAGE_DUE = Duration.ofDays(10);

    private final PaymentGatewayPort gateway;
    private final BillingRepository billing;
    private final QuotaRepository quotas;
    private final UserRepository users;
    private final EmailOutboxPort outbox;
    private final EmailTemplates templates;
    private final Clock clock;
    private final Map<Plan, BigDecimal> prices;
    private final Map<Plan, BigDecimal> extraPrices;
    private final String product;
    private final String returnUrl;
    private final boolean paymentsAvailable;

    /**
     * @param prices monthly price in pesos of each paid plan (STARTER and PRO)
     * @param extraPrices price in pesos of each live invoice past the quota, per paid plan
     * @param returnUrl dashboard page the payer returns to
     * @param paymentsAvailable false when the provider is not configured
     */
    public ManageBillingService(PaymentGatewayPort gateway, BillingRepository billing, QuotaRepository quotas,
            UserRepository users, EmailOutboxPort outbox, EmailTemplates templates, Clock clock,
            Map<Plan, BigDecimal> prices, Map<Plan, BigDecimal> extraPrices, String product, String returnUrl,
            boolean paymentsAvailable) {
        this.gateway = gateway;
        this.billing = billing;
        this.quotas = quotas;
        this.users = users;
        this.outbox = outbox;
        this.templates = templates;
        this.clock = clock;
        this.prices = new EnumMap<>(prices);
        this.extraPrices = new EnumMap<>(extraPrices);
        this.product = product;
        this.returnUrl = returnUrl;
        this.paymentsAvailable = paymentsAvailable;
        for (Plan paid : new Plan[] {Plan.STARTER, Plan.PRO}) {
            Objects.requireNonNull(this.prices.get(paid), "price of " + paid);
            Objects.requireNonNull(this.extraPrices.get(paid), "extra invoice price of " + paid);
        }
    }

    private PaymentInvoicer invoicer = PaymentInvoicer.NONE;

    /** Invoices each new approved payment, for example with the platform's own Factura C. */
    public ManageBillingService invoicingPaymentsWith(PaymentInvoicer invoicer) {
        this.invoicer = Objects.requireNonNull(invoicer, "invoicer");
        return this;
    }

    /** Plan name as it goes on the invoice. */
    private String planLabel(Plan plan) {
        return switch (plan) {
            case STARTER -> "Inicial";
            case PRO -> "Pro";
            default -> plan.name();
        };
    }

    /**
     * Closes the month before the current one: for each paid company, the authorized live invoices of each
     * CUIT past the quota, at the plan's price per extra invoice. Waits until the 2nd so invoices still
     * being authorized at midnight settle. Idempotent: a closed month is never computed again.
     */
    @Override
    public void chargeOverages() {
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, ARGENTINA);
        if (today.getDayOfMonth() < 2) {
            return;
        }
        LocalDate period = today.withDayOfMonth(1).minusMonths(1);
        Instant from = period.atStartOfDay(ARGENTINA).toInstant();
        Instant to = period.plusMonths(1).atStartOfDay(ARGENTINA).toInstant();
        for (UUID tenantId : billing.overageToClose(period, from)) {
            try {
                closeMonth(tenantId, period, from, to, now);
            } catch (RuntimeException e) {
                log.error("Could not close {} for tenant {}; retried on the next run", period, tenantId, e);
            }
        }
    }

    private void closeMonth(UUID tenantId, LocalDate period, Instant from, Instant to, Instant now) {
        Plan plan = billedPlan(tenantId, from);
        BigDecimal unitPrice = plan == null ? null : extraPrices.get(plan);
        long extra = 0;
        if (unitPrice != null) {
            for (long used : quotas.authorizedUsagePerCuit(tenantId, from, to)) {
                extra += Math.max(0, used - plan.defaultQuota());
            }
        }
        BigDecimal amount = unitPrice == null ? BigDecimal.ZERO : unitPrice.multiply(BigDecimal.valueOf(extra));
        // Below the minimum it is not worth a payment: those few invoices are not charged
        boolean charge = amount.compareTo(MINIMUM_CHARGE) >= 0;
        OverageCharge closed = new OverageCharge(tenantId, period, plan == null ? Plan.FREE : plan, extra,
                charge ? amount : BigDecimal.ZERO, charge ? OverageStatus.PENDING : OverageStatus.NONE,
                charge ? now.plus(OVERAGE_DUE) : null);
        if (billing.saveOverage(closed) && charge) {
            log.info("Tenant {} owes {} for {} extra invoices in {}", tenantId, amount, extra, period);
            for (var owner : users.activeProfilesOfCompany(tenantId)) {
                outbox.enqueue(templates.overage(owner.email(), owner.name(), period, extra, amount,
                        closed.dueAt(), owner.locale()));
            }
        }
    }

    /**
     * The plan the month is billed at: the current one, or the subscription's if it was cancelled and its
     * paid period reached into the month. Null for plans without per-invoice billing.
     */
    private Plan billedPlan(UUID tenantId, Instant periodStart) {
        Plan plan = quotas.subscription(tenantId).plan();
        if (plan == Plan.FREE) {
            plan = billing.find(tenantId)
                    .filter(s -> s.currentPeriodEnd() != null && s.currentPeriodEnd().isAfter(periodStart))
                    .map(SubscriptionRecord::plan)
                    .orElse(null);
        }
        return plan != null && extraPrices.containsKey(plan) ? plan : null;
    }

    @Override
    public String payOverage(DashboardSession session, LocalDate period) {
        if (!paymentsAvailable) {
            throw new BillingUnavailableException(null);
        }
        UUID tenantId = session.tenantId();
        OverageCharge charge = billing.overage(tenantId, period)
                .filter(c -> c.status() == OverageStatus.PENDING)
                .orElseThrow(() -> new InvalidDataException("period", Message.of("billing.overage.notPending")));
        String email = billing.find(tenantId).map(SubscriptionRecord::payerEmail)
                .or(() -> users.profile(session.userId()).map(p -> p.email()))
                .orElse("");
        try {
            return gateway.createPayment(OVERAGE_PREFIX + tenantId + ":" + period,
                    product + ": " + charge.extraInvoices() + " facturas extra de " + period.getMonthValue() + "/"
                            + period.getYear(),
                    charge.amount(), email, returnUrl).url();
        } catch (RuntimeException e) {
            throw new BillingUnavailableException(e);
        }
    }

    private void overagePayment(ProviderPayment payment) {
        String[] parts = payment.reference().substring(OVERAGE_PREFIX.length()).split(":", 2);
        UUID tenantId;
        LocalDate period;
        try {
            tenantId = UUID.fromString(parts[0]);
            period = LocalDate.parse(parts[1]);
        } catch (RuntimeException e) {
            log.warn("Payment {} with an invalid reference", payment.id());
            return;
        }
        Optional<OverageCharge> charge = billing.overage(tenantId, period);
        if (charge.isEmpty() || payment.amount().compareTo(charge.get().amount()) < 0) {
            log.error("Overage payment {} of tenant {} for {} does not match its charge", payment.id(), tenantId,
                    period);
            return;
        }
        if (billing.registerPayment(payment.id(), tenantId, "OVERAGE", charge.get().plan(), payment.amount())) {
            billing.markOveragePaid(tenantId, period, clock.instant());
            invoicer.paid(tenantId, payment.id(), payment.amount(), product + " - facturas extra de "
                    + period.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.forLanguageTag("es-AR"))));
            log.info("Tenant {} paid its extra invoices of {}", tenantId, period);
        }
    }

    @Override
    public BillingOverview overview(DashboardSession session) {
        Plan plan = quotas.subscription(session.tenantId()).plan();
        Optional<SubscriptionRecord> active = activeSubscription(session.tenantId());
        Map<Plan, BigDecimal> charges = new EnumMap<>(Plan.class);
        for (Plan paid : prices.keySet()) {
            if (plan == Plan.FREE || plan == Plan.ENTERPRISE || active.isEmpty()) {
                if (paid != plan && plan != Plan.ENTERPRISE) {
                    charges.put(paid, prices.get(paid));
                }
            } else if (price(paid).compareTo(price(active.get().plan())) > 0) {
                charges.put(paid, upgradeCharge(active.get(), paid));
            }
        }
        Optional<SubscriptionRecord> current = billing.find(session.tenantId())
                .filter(s -> s.status() != Status.PENDING);
        Instant now = clock.instant();
        List<PendingOverage> pending = billing.pendingOverages(session.tenantId()).stream()
                .map(c -> new PendingOverage(c.period(), c.extraInvoices(), c.amount(), c.dueAt(),
                        c.dueAt() != null && c.dueAt().isBefore(now)))
                .toList();
        return new BillingOverview(plan, paymentsAvailable, Map.copyOf(prices), charges,
                current.map(SubscriptionRecord::currentPeriodEnd).orElse(null),
                current.map(SubscriptionRecord::planAtPeriodEnd).orElse(null),
                current.map(SubscriptionRecord::payerEmail).orElse(null), Map.copyOf(extraPrices), pending);
    }

    @Override
    public PlanChange changePlan(DashboardSession session, Plan target, String payerEmail) {
        UUID tenantId = session.tenantId();
        if (target == Plan.ENTERPRISE) {
            throw new InvalidDataException("plan", Message.of("billing.enterpriseByContact"));
        }
        if (!paymentsAvailable) {
            throw new BillingUnavailableException(null);
        }
        Plan current = quotas.subscription(tenantId).plan();
        Optional<SubscriptionRecord> active = activeSubscription(tenantId);
        if (active.isEmpty()) {
            Optional<SubscriptionRecord> cancelled = billing.find(tenantId)
                    .filter(s -> s.status() == Status.CANCELLED && s.planAtPeriodEnd() == Plan.FREE);
            if (target == Plan.FREE) {
                if (cancelled.isPresent()) {
                    return new PlanChange(null, current, Plan.FREE);
                }
                throw new InvalidDataException("plan", Message.of("billing.samePlan"));
            }
            if (target == current && cancelled.isEmpty()) {
                throw new InvalidDataException("plan", Message.of("billing.samePlan"));
            }
            return subscribe(session, target, payerEmail, current);
        }

        SubscriptionRecord subscription = active.get();
        try {
            if (target == subscription.plan()) {
                if (subscription.planAtPeriodEnd() == null) {
                    throw new InvalidDataException("plan", Message.of("billing.samePlan"));
                }
                // Keeps the current plan: undoes the scheduled downgrade
                gateway.changeAmount(subscription.providerId(), price(target), reason(target));
                billing.save(subscription.with(target, Status.ACTIVE, subscription.currentPeriodEnd(), null));
                return new PlanChange(null, target, null);
            }
            if (target == Plan.FREE) {
                gateway.cancel(subscription.providerId());
                if (subscription.currentPeriodEnd() == null || !subscription.currentPeriodEnd().isAfter(clock.instant())) {
                    billing.changePlan(tenantId, Plan.FREE);
                    billing.save(subscription.with(subscription.plan(), Status.CANCELLED,
                            subscription.currentPeriodEnd(), null));
                    return new PlanChange(null, Plan.FREE, null);
                }
                billing.save(subscription.with(subscription.plan(), Status.CANCELLED,
                        subscription.currentPeriodEnd(), Plan.FREE));
                return new PlanChange(null, subscription.plan(), Plan.FREE);
            }
            if (price(target).compareTo(price(subscription.plan())) < 0) {
                gateway.changeAmount(subscription.providerId(), price(target), reason(target));
                billing.save(subscription.with(subscription.plan(), Status.ACTIVE,
                        subscription.currentPeriodEnd(), target));
                return new PlanChange(null, subscription.plan(), target);
            }
            BigDecimal charge = upgradeCharge(subscription, target);
            if (charge.compareTo(MINIMUM_CHARGE) < 0) {
                applyUpgrade(subscription, target);
                return new PlanChange(null, target, null);
            }
            Checkout checkout = gateway.createPayment(
                    UPGRADE_PREFIX + tenantId + ":" + target.code() + ":" + subscription.providerId(),
                    reason(target) + " (diferencia por cambio de plan)",
                    charge, subscription.payerEmail(), returnUrl);
            return new PlanChange(checkout.url(), subscription.plan(), subscription.planAtPeriodEnd());
        } catch (InvalidDataException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new BillingUnavailableException(e);
        }
    }

    private PlanChange subscribe(DashboardSession session, Plan target, String payerEmail, Plan current) {
        String email = payerEmail == null || payerEmail.isBlank()
                ? users.profile(session.userId()).map(p -> p.email()).orElse("")
                : payerEmail.strip().toLowerCase(java.util.Locale.ROOT);
        if (!EMAIL.matcher(email).matches() || email.length() > 254) {
            throw new InvalidDataException("payer_email", Message.of("billing.payerEmail.invalid"));
        }
        Optional<SubscriptionRecord> previous = billing.find(session.tenantId());
        Checkout checkout;
        try {
            checkout = gateway.createSubscription(
                    SUBSCRIPTION_PREFIX + session.tenantId() + ":" + target.code(), reason(target), price(target),
                    email, returnUrl);
        } catch (RuntimeException e) {
            throw new BillingUnavailableException(e);
        }
        // An older link that was never paid must not be authorized later and charge in parallel
        previous.filter(s -> s.status() == Status.PENDING).ifPresent(s -> cancelQuietly(s.providerId()));
        // A cancelled subscription keeps its paid period: the new plan starts now anyway
        billing.save(new SubscriptionRecord(session.tenantId(), checkout.id(), target, Status.PENDING, email,
                null, null));
        return new PlanChange(checkout.url(), current, previous.map(SubscriptionRecord::planAtPeriodEnd).orElse(null));
    }

    @Override
    public void handleNotification(String type, String id) {
        if (type == null || id == null || id.isBlank()) {
            return;
        }
        // An id the provider does not know (for example a simulated notification) is ignored
        switch (type) {
            case "subscription_preapproval" -> Optional.ofNullable(gateway.subscription(id))
                    .ifPresent(this::subscriptionChanged);
            case "subscription_authorized_payment" -> Optional.ofNullable(gateway.recurringPayment(id))
                    .ifPresent(this::recurringPayment);
            case "payment" -> Optional.ofNullable(gateway.payment(id)).ifPresent(this::payment);
            default -> log.debug("Ignored billing notification {} {}", type, id);
        }
    }

    private void subscriptionChanged(ProviderSubscription notified) {
        // The reference we created must match: a subscription is never applied to another company
        Optional<SubscriptionRecord> found = billing.findByProviderId(notified.id())
                .filter(s -> notified.reference() != null
                        && notified.reference().startsWith(SUBSCRIPTION_PREFIX + s.tenantId() + ":"));
        if (found.isEmpty()) {
            log.warn("Notification for unknown subscription {}", notified.id());
            return;
        }
        SubscriptionRecord subscription = found.get();
        switch (notified.status()) {
            case "authorized" -> {
                if (subscription.status() == Status.PENDING) {
                    billing.changePlan(subscription.tenantId(), subscription.plan());
                    billing.save(subscription.with(subscription.plan(), Status.ACTIVE, notified.nextPaymentDate(), null));
                    log.info("Subscription {} active: tenant {} on {}", notified.id(), subscription.tenantId(),
                            subscription.plan());
                } else if (subscription.status() == Status.ACTIVE) {
                    billing.save(subscription.with(subscription.plan(), Status.ACTIVE,
                            later(subscription.currentPeriodEnd(), notified.nextPaymentDate()),
                            subscription.planAtPeriodEnd()));
                }
            }
            case "cancelled" -> {
                if (subscription.status() == Status.ACTIVE) {
                    // Cancelled from Mercado Pago: the paid period is kept
                    billing.save(subscription.with(subscription.plan(), Status.CANCELLED,
                            subscription.currentPeriodEnd(), Plan.FREE));
                    applyScheduledChanges();
                } else if (subscription.status() == Status.PENDING) {
                    billing.save(subscription.with(subscription.plan(), Status.CANCELLED, null, null));
                }
            }
            case "paused" -> {
                // The provider pauses it after failed charges: the plan is no longer paid
                if (subscription.status() == Status.ACTIVE) {
                    billing.changePlan(subscription.tenantId(), Plan.FREE);
                    billing.save(subscription.with(subscription.plan(), Status.CANCELLED,
                            subscription.currentPeriodEnd(), null));
                    cancelQuietly(subscription.providerId());
                    log.info("Subscription {} paused by the provider: tenant {} back to FREE", notified.id(),
                            subscription.tenantId());
                }
            }
            default -> log.debug("Subscription {} is {}", notified.id(), notified.status());
        }
    }

    private void recurringPayment(ProviderPayment payment) {
        if (!payment.approved() || payment.subscriptionId() == null) {
            return;
        }
        Optional<SubscriptionRecord> found = billing.findByProviderId(payment.subscriptionId());
        if (found.isEmpty()) {
            return;
        }
        SubscriptionRecord subscription = found.get();
        Plan paidFor = subscription.planAtPeriodEnd() != null && subscription.planAtPeriodEnd() != Plan.FREE
                ? subscription.planAtPeriodEnd() : subscription.plan();
        if (!billing.registerPayment(payment.id(), subscription.tenantId(), "RECURRING", paidFor, payment.amount())) {
            return;
        }
        invoicer.paid(subscription.tenantId(), payment.id(), payment.amount(),
                "Suscripción " + product + " - plan " + planLabel(paidFor));
        Instant nextCharge = gateway.subscription(subscription.providerId()).nextPaymentDate();
        if (paidFor != subscription.plan()) {
            // The renewal is the moment a scheduled downgrade starts
            billing.changePlan(subscription.tenantId(), paidFor);
            billing.save(subscription.with(paidFor, Status.ACTIVE, nextCharge, null));
        } else {
            billing.save(subscription.with(subscription.plan(), subscription.status(),
                    later(subscription.currentPeriodEnd(), nextCharge), subscription.planAtPeriodEnd()));
        }
    }

    private void payment(ProviderPayment payment) {
        String reference = payment.reference();
        if (reference == null || !payment.approved()) {
            return;
        }
        if (reference.startsWith(OVERAGE_PREFIX)) {
            overagePayment(payment);
            return;
        }
        if (!reference.startsWith(UPGRADE_PREFIX)) {
            return;
        }
        String[] parts = reference.substring(UPGRADE_PREFIX.length()).split(":", 3);
        if (parts.length != 3) {
            return;
        }
        UUID tenantId;
        Plan target;
        try {
            tenantId = UUID.fromString(parts[0]);
            target = Plan.from(parts[1]);
        } catch (IllegalArgumentException e) {
            log.warn("Payment {} with an invalid reference", payment.id());
            return;
        }
        if (!billing.registerPayment(payment.id(), tenantId, "UPGRADE", target, payment.amount())) {
            return;
        }
        invoicer.paid(tenantId, payment.id(), payment.amount(),
                product + " - cambio al plan " + planLabel(target) + " (diferencia del período)");
        Optional<SubscriptionRecord> subscription = activeSubscription(tenantId)
                .filter(s -> s.providerId().equals(parts[2]));
        if (subscription.isEmpty()) {
            // Paid for a subscription that is no longer active: it must be refunded by hand
            log.error("Upgrade payment {} of tenant {} without its active subscription {}: refund it",
                    payment.id(), tenantId, parts[2]);
            return;
        }
        applyUpgrade(subscription.get(), target);
    }

    @Override
    public void applyScheduledChanges() {
        Instant now = clock.instant();
        for (SubscriptionRecord subscription : billing.withChangeDue(now)) {
            Plan next = subscription.planAtPeriodEnd();
            billing.changePlan(subscription.tenantId(), next);
            if (next == Plan.FREE) {
                billing.save(subscription.with(subscription.plan(), Status.CANCELLED,
                        subscription.currentPeriodEnd(), null));
            } else {
                billing.save(subscription.with(next, Status.ACTIVE, subscription.currentPeriodEnd(), null));
            }
            log.info("Tenant {} moved to {} at the end of its paid period", subscription.tenantId(), next);
        }
    }

    private void applyUpgrade(SubscriptionRecord subscription, Plan target) {
        gateway.changeAmount(subscription.providerId(), price(target), reason(target));
        billing.changePlan(subscription.tenantId(), target);
        billing.save(subscription.with(target, Status.ACTIVE, subscription.currentPeriodEnd(), null));
        log.info("Tenant {} upgraded to {}", subscription.tenantId(), target);
    }

    /**
     * The price difference for the part of the paid period that is left, rounded up to whole pesos. The
     * period is the month before the next charge.
     */
    BigDecimal upgradeCharge(SubscriptionRecord subscription, Plan target) {
        BigDecimal difference = price(target).subtract(price(subscription.plan()));
        Instant end = subscription.currentPeriodEnd();
        if (end == null) {
            return difference.setScale(0, RoundingMode.CEILING);
        }
        Instant start = end.atZone(ARGENTINA).minusMonths(1).toInstant();
        long total = Duration.between(start, end).toSeconds();
        long left = Math.clamp(Duration.between(clock.instant(), end).toSeconds(), 0, total);
        return difference.multiply(BigDecimal.valueOf(left))
                .divide(BigDecimal.valueOf(total), 0, RoundingMode.CEILING);
    }

    private Optional<SubscriptionRecord> activeSubscription(UUID tenantId) {
        return billing.find(tenantId).filter(s -> s.status() == Status.ACTIVE);
    }

    private BigDecimal price(Plan plan) {
        BigDecimal price = prices.get(plan);
        if (price == null) {
            throw new IllegalArgumentException("No price for " + plan);
        }
        return price;
    }

    private String reason(Plan plan) {
        return product + " " + (plan == Plan.STARTER ? "Inicial" : "Pro");
    }

    private void cancelQuietly(String providerId) {
        try {
            gateway.cancel(providerId);
        } catch (RuntimeException e) {
            log.warn("Could not cancel subscription {} at the provider", providerId, e);
        }
    }

    private static Instant later(Instant a, Instant b) {
        if (a == null) {
            return b;
        }
        return b == null || a.isAfter(b) ? a : b;
    }
}
