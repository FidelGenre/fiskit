package com.invoicing.application.port.in;

import com.invoicing.domain.billing.Plan;
import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;

/**
 * The CUIT reached its monthly quota of live invoices and cannot go past it: the plan stops there, or the
 * company did not pay the extra invoices of a previous month in time.
 */
public class QuotaExceededException extends LocalizedException {

    private final Plan plan;
    private final int quota;
    private final boolean overdue;

    public QuotaExceededException(Plan plan, int quota) {
        this(plan, quota, false);
    }

    /** @param overdue blocked because of unpaid extra invoices, not because of the plan */
    public QuotaExceededException(Plan plan, int quota, boolean overdue) {
        super(Message.of(overdue ? "quota.overdue" : "quota.exceeded", quota));
        this.plan = plan;
        this.quota = quota;
        this.overdue = overdue;
    }

    public boolean overdue() {
        return overdue;
    }

    public Plan plan() {
        return plan;
    }

    public int quota() {
        return quota;
    }
}
