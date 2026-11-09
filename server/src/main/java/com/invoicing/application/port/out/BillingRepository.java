package com.invoicing.application.port.out;

import com.invoicing.domain.billing.Plan;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** How each company pays for its plan. */
public interface BillingRepository {

    Optional<SubscriptionRecord> find(UUID tenantId);

    Optional<SubscriptionRecord> findByProviderId(String providerId);

    /** Creates or replaces the company's subscription. */
    void save(SubscriptionRecord subscription);

    /** Sets the plan the quota is measured against (tenants.plan). */
    void changePlan(UUID tenantId, Plan plan);

    /**
     * Records a confirmed payment.
     *
     * @return true the first time; false if that payment was already recorded
     */
    boolean registerPayment(String providerId, UUID tenantId, String kind, Plan plan, BigDecimal amount);

    /** Subscriptions with a change scheduled for a period that already ended. */
    List<SubscriptionRecord> withChangeDue(Instant now);

    enum Status { PENDING, ACTIVE, CANCELLED }

    /**
     * @param plan the plan being paid for
     * @param currentPeriodEnd date of the next charge; the paid period ends then
     * @param planAtPeriodEnd downgrade (or FREE, after cancelling) applied when the period ends
     */
    record SubscriptionRecord(UUID tenantId, String providerId, Plan plan, Status status, String payerEmail,
            Instant currentPeriodEnd, Plan planAtPeriodEnd) {

        public SubscriptionRecord with(Plan plan, Status status, Instant currentPeriodEnd, Plan planAtPeriodEnd) {
            return new SubscriptionRecord(tenantId, providerId, plan, status, payerEmail, currentPeriodEnd,
                    planAtPeriodEnd);
        }
    }
}
