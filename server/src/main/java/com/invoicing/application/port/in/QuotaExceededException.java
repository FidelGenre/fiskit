package com.invoicing.application.port.in;

import com.invoicing.domain.billing.Plan;
import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;

/** The plan stops issuing live invoices at its monthly quota, and the CUIT reached it. */
public class QuotaExceededException extends LocalizedException {

    private final Plan plan;
    private final int quota;

    public QuotaExceededException(Plan plan, int quota) {
        super(Message.of("quota.exceeded", quota));
        this.plan = plan;
        this.quota = quota;
    }

    public Plan plan() {
        return plan;
    }

    public int quota() {
        return quota;
    }
}
