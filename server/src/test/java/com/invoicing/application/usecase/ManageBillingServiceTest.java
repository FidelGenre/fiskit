package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.BillingUnavailableException;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ManageBillingUseCase.PlanChange;
import com.invoicing.application.port.out.BillingRepository;
import com.invoicing.application.port.out.PaymentGatewayPort;
import com.invoicing.domain.billing.Plan;
import com.invoicing.domain.billing.Subscription;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ManageBillingServiceTest {

    // 00:00 of November 9 in Argentina; the paid month runs until December 9
    private static final Instant SUBSCRIBED = Instant.parse("2026-11-09T03:00:00Z");
    private static final Instant NEXT_CHARGE = Instant.parse("2026-12-09T03:00:00Z");

    private final TestAccounts.MutableClock clock = new TestAccounts.MutableClock(SUBSCRIBED);
    private final FakeGateway gateway = new FakeGateway();
    private final InMemoryBilling billing = new InMemoryBilling();
    private final TestAccounts.InMemoryUsers users = new TestAccounts.InMemoryUsers();
    private DashboardSession session;
    private ManageBillingService service;

    @BeforeEach
    void prepare() {
        var owner = users.registerCompany("Acme", "Ana", "ana@acme.test", "hash", Locale.forLanguageTag("es"));
        session = new DashboardSession(owner.tenantId(), owner.userId());
        service = service(true);
    }

    private ManageBillingService service(boolean available) {
        return new ManageBillingService(gateway, billing, billing, users, clock,
                Map.of(Plan.STARTER, new BigDecimal("13000"), Plan.PRO, new BigDecimal("30000")),
                "FisKit", "https://fiskit.test/dashboard/billing", available);
    }

    @Test
    void subscribingChangesThePlanOnlyWhenThePayerAuthorizes() {
        PlanChange change = service.changePlan(session, Plan.STARTER, null);

        assertThat(change.checkoutUrl()).isEqualTo("https://mp.test/sub-1");
        assertThat(gateway.created).containsExactly("subscription 13000 ana@acme.test");
        assertThat(billing.plan).isEqualTo(Plan.FREE);

        gateway.authorize("sub-1");
        service.handleNotification("subscription_preapproval", "sub-1");

        assertThat(billing.plan).isEqualTo(Plan.STARTER);
        assertThat(billing.subscription.status()).isEqualTo(BillingRepository.Status.ACTIVE);
        assertThat(billing.subscription.currentPeriodEnd()).isEqualTo(NEXT_CHARGE);
    }

    @Test
    void aSubscriptionOfAnotherCompanyIsIgnored() {
        service.changePlan(session, Plan.PRO, "payer@acme.test");
        gateway.subscriptions.put("sub-1", new PaymentGatewayPort.ProviderSubscription(
                "sub-1", "sub:" + UUID.randomUUID() + ":PRO", "authorized", NEXT_CHARGE));

        service.handleNotification("subscription_preapproval", "sub-1");

        assertThat(billing.plan).isEqualTo(Plan.FREE);
    }

    @Test
    void upgradingTheSameDayChargesTheWholeDifference() {
        subscribedTo(Plan.STARTER);

        PlanChange change = service.changePlan(session, Plan.PRO, null);

        assertThat(gateway.created).last().isEqualTo("payment 17000");
        assertThat(change.checkoutUrl()).isNotNull();
        assertThat(billing.plan).isEqualTo(Plan.STARTER);
    }

    @Test
    void upgradingHalfwayChargesHalfTheDifferenceAndAppliesOnceWhenPaid() {
        subscribedTo(Plan.STARTER);
        clock.advance(Duration.ofDays(15));

        assertThat(service.overview(session).upgradeCharges()).containsEntry(Plan.PRO, new BigDecimal("8500"));
        service.changePlan(session, Plan.PRO, null);
        assertThat(gateway.created).last().isEqualTo("payment 8500");

        gateway.payments.put("pay-1", new PaymentGatewayPort.ProviderPayment("pay-1",
                gateway.lastReference, true, new BigDecimal("8500"), null));
        service.handleNotification("payment", "pay-1");
        service.handleNotification("payment", "pay-1");

        assertThat(billing.plan).isEqualTo(Plan.PRO);
        assertThat(gateway.amountChanges).containsExactly("sub-1 30000");
        assertThat(billing.subscription.currentPeriodEnd()).isEqualTo(NEXT_CHARGE);
    }

    @Test
    void anUnpaidUpgradeChangesNothing() {
        subscribedTo(Plan.STARTER);
        service.changePlan(session, Plan.PRO, null);
        gateway.payments.put("pay-1", new PaymentGatewayPort.ProviderPayment("pay-1",
                gateway.lastReference, false, new BigDecimal("17000"), null));

        service.handleNotification("payment", "pay-1");

        assertThat(billing.plan).isEqualTo(Plan.STARTER);
    }

    @Test
    void downgradingKeepsThePlanUntilTheRenewal() {
        subscribedTo(Plan.PRO);

        PlanChange change = service.changePlan(session, Plan.STARTER, null);

        assertThat(change.checkoutUrl()).isNull();
        assertThat(change.planAtPeriodEnd()).isEqualTo(Plan.STARTER);
        assertThat(gateway.amountChanges).containsExactly("sub-1 13000");
        assertThat(billing.plan).isEqualTo(Plan.PRO);

        clock.advance(Duration.ofDays(30));
        gateway.subscriptions.put("sub-1", new PaymentGatewayPort.ProviderSubscription(
                "sub-1", "sub:" + session.tenantId() + ":PRO", "authorized", NEXT_CHARGE.plus(Duration.ofDays(31))));
        gateway.recurring.put("rp-1", new PaymentGatewayPort.ProviderPayment("rp-1", null, true,
                new BigDecimal("13000"), "sub-1"));
        service.handleNotification("subscription_authorized_payment", "rp-1");

        assertThat(billing.plan).isEqualTo(Plan.STARTER);
        assertThat(billing.subscription.planAtPeriodEnd()).isNull();
    }

    @Test
    void cancellingKeepsThePaidPeriodAndThenGoesBackToFree() {
        subscribedTo(Plan.STARTER);

        service.changePlan(session, Plan.FREE, null);
        service.applyScheduledChanges();

        assertThat(gateway.cancelled).containsExactly("sub-1");
        assertThat(billing.plan).isEqualTo(Plan.STARTER);

        clock.advance(Duration.ofDays(31));
        service.applyScheduledChanges();

        assertThat(billing.plan).isEqualTo(Plan.FREE);
    }

    @Test
    void aSubscriptionPausedForFailedChargesGoesBackToFreeAtOnce() {
        subscribedTo(Plan.PRO);
        gateway.subscriptions.put("sub-1", new PaymentGatewayPort.ProviderSubscription(
                "sub-1", "sub:" + session.tenantId() + ":PRO", "paused", null));

        service.handleNotification("subscription_preapproval", "sub-1");

        assertThat(billing.plan).isEqualTo(Plan.FREE);
    }

    @Test
    void notificationsForIdsTheProviderDoesNotKnowAreIgnored() {
        service.handleNotification("payment", "123456");
        service.handleNotification("subscription_preapproval", "unknown");
        service.handleNotification("subscription_authorized_payment", "unknown");

        assertThat(billing.plan).isEqualTo(Plan.FREE);
    }

    @Test
    void enterpriseIsByContactAndPaymentsMayBeOff() {
        assertThatThrownBy(() -> service.changePlan(session, Plan.ENTERPRISE, null))
                .isInstanceOf(InvalidDataException.class);
        assertThatThrownBy(() -> service(false).changePlan(session, Plan.STARTER, null))
                .isInstanceOf(BillingUnavailableException.class);
        assertThatThrownBy(() -> service.changePlan(session, Plan.STARTER, "no-email"))
                .isInstanceOf(InvalidDataException.class);
    }

    private void subscribedTo(Plan plan) {
        service.changePlan(session, plan, null);
        gateway.authorize("sub-1");
        service.handleNotification("subscription_preapproval", "sub-1");
        assertThat(billing.plan).isEqualTo(plan);
        gateway.created.clear();
    }

    /** Records what was asked of the provider; statuses are set by each test. */
    private static final class FakeGateway implements PaymentGatewayPort {

        final List<String> created = new ArrayList<>();
        final List<String> amountChanges = new ArrayList<>();
        final List<String> cancelled = new ArrayList<>();
        final Map<String, ProviderSubscription> subscriptions = new HashMap<>();
        final Map<String, ProviderPayment> payments = new HashMap<>();
        final Map<String, ProviderPayment> recurring = new HashMap<>();
        final Map<String, String> references = new HashMap<>();
        String lastReference;
        private int sequence;

        void authorize(String id) {
            subscriptions.put(id, new ProviderSubscription(id, references.get(id), "authorized", NEXT_CHARGE));
        }

        @Override
        public Checkout createSubscription(String reference, String reason, BigDecimal monthlyAmount,
                String payerEmail, String backUrl) {
            String id = "sub-" + ++sequence;
            references.put(id, reference);
            created.add("subscription " + monthlyAmount.toPlainString() + " " + payerEmail);
            return new Checkout(id, "https://mp.test/" + id);
        }

        @Override
        public Checkout createPayment(String reference, String title, BigDecimal amount, String payerEmail,
                String backUrl) {
            lastReference = reference;
            created.add("payment " + amount.toPlainString());
            return new Checkout("pref-" + ++sequence, "https://mp.test/pay");
        }

        @Override
        public ProviderSubscription subscription(String id) {
            return subscriptions.get(id);
        }

        @Override
        public ProviderPayment payment(String id) {
            return payments.get(id);
        }

        @Override
        public ProviderPayment recurringPayment(String id) {
            return recurring.get(id);
        }

        @Override
        public void changeAmount(String subscriptionId, BigDecimal monthlyAmount, String reason) {
            amountChanges.add(subscriptionId + " " + monthlyAmount.toPlainString());
        }

        @Override
        public void cancel(String subscriptionId) {
            cancelled.add(subscriptionId);
        }
    }

    /** One company: its subscription, its plan and the recorded payments. Also its quota plan. */
    private static final class InMemoryBilling implements BillingRepository, com.invoicing.application.port.out.QuotaRepository {

        SubscriptionRecord subscription;
        Plan plan = Plan.FREE;
        final Set<String> payments = new HashSet<>();

        @Override
        public Optional<SubscriptionRecord> find(UUID tenantId) {
            return Optional.ofNullable(subscription);
        }

        @Override
        public Optional<SubscriptionRecord> findByProviderId(String providerId) {
            return Optional.ofNullable(subscription).filter(s -> s.providerId().equals(providerId));
        }

        @Override
        public void save(SubscriptionRecord s) {
            subscription = s;
        }

        @Override
        public void changePlan(UUID tenantId, Plan plan) {
            this.plan = plan;
        }

        @Override
        public boolean registerPayment(String providerId, UUID tenantId, String kind, Plan plan, BigDecimal amount) {
            return payments.add(providerId);
        }

        @Override
        public List<SubscriptionRecord> withChangeDue(Instant now) {
            return subscription != null && subscription.planAtPeriodEnd() != null
                    && (subscription.currentPeriodEnd() == null || !subscription.currentPeriodEnd().isAfter(now))
                    ? List.of(subscription) : List.of();
        }

        @Override
        public Subscription subscription(UUID tenantId) {
            return new Subscription(plan, null);
        }

        @Override
        public long liveUsage(UUID tenantId, UUID credentialId, Instant from) {
            return 0;
        }

        @Override
        public boolean registerNotice(UUID tenantId, UUID credentialId, java.time.LocalDate period, int threshold) {
            return true;
        }
    }
}
