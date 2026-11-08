package com.invoicing.infrastructure.email;

import com.invoicing.application.port.out.EmailOutboxPort.Email;

/** External service that delivers the emails (Resend, or the log in development). */
public interface EmailProvider {

    /**
     * @param idempotencyKey the same on every retry: if a previous send arrived but was not recorded
     *     (for example, a restart in the middle of a deploy), the provider does not duplicate it
     * @return the id assigned by the provider
     * @throws SendFailedException if it could not be sent
     */
    String send(Email email, String idempotencyKey);

    /** @param retryable false if retrying will not change the result (e.g. invalid sender) */
    class SendFailedException extends RuntimeException {

        private final boolean retryable;

        public SendFailedException(String message, boolean retryable) {
            super(message);
            this.retryable = retryable;
        }

        public boolean retryable() {
            return retryable;
        }
    }
}
