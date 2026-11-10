package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.domain.billing.Plan;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Paid plans: subscribe, upgrade, downgrade and cancel, and the provider's notifications. */
public interface ManageBillingUseCase {

    BillingOverview overview(DashboardSession session);

    /**
     * Moves the company to another plan. Upgrades from the free plan subscribe; upgrades between paid plans
     * charge the prorated difference first; downgrades and cancellations wait until the paid period ends.
     *
     * @param payerEmail email of the payer's Mercado Pago account; only used when subscribing
     * @return where to send the person to pay, or no URL if the change needs no payment
     * @throws InvalidDataException if the plan cannot be chosen online (enterprise) or is the current one
     * @throws BillingUnavailableException if payments are not available
     */
    PlanChange changePlan(DashboardSession session, Plan target, String payerEmail);

    /** Handles a provider notification. Idempotent: the provider may repeat it. */
    void handleNotification(String type, String id);

    /** Applies the downgrades and cancellations whose paid period ended. */
    void applyScheduledChanges();

    /** Closes the previous month and charges the live invoices issued past the quota. Idempotent. */
    void chargeOverages();

    /**
     * Starts paying the extra invoices of a closed month.
     *
     * @param period first day of the month
     * @return where to send the person to pay
     * @throws InvalidDataException if that month has nothing pending
     * @throws BillingUnavailableException if payments are not available
     */
    String payOverage(DashboardSession session, LocalDate period);

    /**
     * @param upgradeCharges for each higher paid plan, what moving to it costs today
     * @param planAtPeriodEnd scheduled downgrade or cancellation; null if none
     * @param extraPrices price of each invoice past the quota, per paid plan
     * @param pendingOverages extra invoices of closed months not paid yet, oldest first
     */
    record BillingOverview(Plan plan, boolean paymentsAvailable, Map<Plan, BigDecimal> prices,
            Map<Plan, BigDecimal> upgradeCharges, Instant currentPeriodEnd, Plan planAtPeriodEnd,
            String payerEmail, Map<Plan, BigDecimal> extraPrices, List<PendingOverage> pendingOverages) {
    }

    /** @param overdue the due date passed: issuing stops at the quota until it is paid */
    record PendingOverage(LocalDate period, long extraInvoices, BigDecimal amount, Instant dueAt,
            boolean overdue) {
    }

    /** @param checkoutUrl null when the change was applied or scheduled without a payment */
    record PlanChange(String checkoutUrl, Plan plan, Plan planAtPeriodEnd) {
    }
}
