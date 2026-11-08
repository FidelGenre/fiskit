package com.invoicing.application.port.in;

public interface ReconcileInvoicesUseCase {

    /**
     * Resolves invoices left with an uncertain result, even if the client never retries: authorizes them
     * if the tax authority has them, or leaves them PENDING if not. Safe to run on several instances at
     * once.
     */
    Summary reconcilePending();

    /** @param failed could not be queried now (for example, the tax authority is not responding); retried later */
    record Summary(int authorized, int released, int failed) {

        public int total() {
            return authorized + released + failed;
        }
    }
}
