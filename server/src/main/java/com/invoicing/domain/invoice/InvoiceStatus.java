package com.invoicing.domain.invoice;

/** Values of the invoices.status column. */
public enum InvoiceStatus {
    /** Registered; nothing has been sent to the tax authority yet. */
    PENDING,
    /** Has a number assigned and is being sent to the tax authority. */
    PROCESSING,
    AUTHORIZED,
    REJECTED,
    /** Unknown whether the tax authority authorized it; resolved by querying before retrying. */
    RECONCILING,
    FAILED;

    public boolean isFinal() {
        return this == AUTHORIZED || this == REJECTED || this == FAILED;
    }
}
