package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.domain.billing.Plan;
import java.math.BigDecimal;
import java.time.Instant;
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

    /**
     * @param upgradeCharges for each higher paid plan, what moving to it costs today
     * @param planAtPeriodEnd scheduled downgrade or cancellation; null if none
     */
    record BillingOverview(Plan plan, boolean paymentsAvailable, Map<Plan, BigDecimal> prices,
            Map<Plan, BigDecimal> upgradeCharges, Instant currentPeriodEnd, Plan planAtPeriodEnd,
            String payerEmail) {
    }

    /** @param checkoutUrl null when the change was applied or scheduled without a payment */
    record PlanChange(String checkoutUrl, Plan plan, Plan planAtPeriodEnd) {
    }
}
