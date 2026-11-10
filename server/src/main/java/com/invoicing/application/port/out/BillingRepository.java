package com.invoicing.application.port.out;

import com.invoicing.domain.billing.Plan;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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

    /**
     * Companies whose month may have extra invoices to bill and that were not closed for it yet: on a paid
     * plan now, or with a subscription whose paid period reached into that month.
     */
    List<UUID> overageToClose(LocalDate period, Instant periodStart);

    /**
     * Records the closed month of a company.
     *
     * @return true the first time; false if the month was already closed (another server did it)
     */
    boolean saveOverage(OverageCharge charge);

    /** Unpaid extra invoices of the company, oldest first. */
    List<OverageCharge> pendingOverages(UUID tenantId);

    Optional<OverageCharge> overage(UUID tenantId, LocalDate period);

    /** @return true if the charge was pending and is now paid */
    boolean markOveragePaid(UUID tenantId, LocalDate period, Instant paidAt);

    enum Status { PENDING, ACTIVE, CANCELLED }

    /** NONE: nothing to charge that month. */
    enum OverageStatus { NONE, PENDING, PAID }

    /**
     * Live invoices issued past the quota in one month.
     *
     * @param period first day of the month
     * @param dueAt after it, issuing stops at the quota until it is paid; null when there is nothing to pay
     */
    record OverageCharge(UUID tenantId, LocalDate period, Plan plan, long extraInvoices, BigDecimal amount,
            OverageStatus status, Instant dueAt) {
    }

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
