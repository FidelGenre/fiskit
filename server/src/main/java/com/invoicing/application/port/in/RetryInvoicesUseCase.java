package com.invoicing.application.port.in;

/**
 * Issues in the background the invoices that could not reach the tax authority, with spaced attempts
 * for up to a day. Safe to run on several instances at once: each invoice is sent under the numbering
 * lock and re-read under it.
 */
public interface RetryInvoicesUseCase {

    Summary retryDue();

    /**
     * @param rescheduled the tax authority is still down; tried again later
     * @param failed gave up: too old, or an error that a retry will not fix
     */
    record Summary(int authorized, int rejected, int rescheduled, int failed) {

        public int total() {
            return authorized + rejected + rescheduled + failed;
        }
    }
}
