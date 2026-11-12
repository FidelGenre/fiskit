package com.invoicing.application.port.out;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** A payment provider (Mercado Pago) seen from the companies that connect their own account by OAuth. */
public interface SellerPaymentsPort {

    /** False when the platform's OAuth application is not configured. */
    boolean available();

    /**
     * Where to send the company to authorize the platform; it comes back with a code and this state.
     *
     * @param codeChallenge PKCE S256 challenge of the verifier sent later with the code
     */
    String authorizationUrl(String state, String codeChallenge);

    /** Exchanges the code of the redirect for the account's tokens, proving the PKCE verifier. */
    Tokens exchange(String code, String codeVerifier);

    Tokens refresh(String refreshToken);

    /**
     * The account's payments created or updated in the last {@code hours}, newest first, whatever their
     * origin (payment links, QR, transfers, cards).
     */
    java.util.List<SellerPayment> recentPayments(String accessToken, int hours);

    /** The payment as the provider has it; empty if it does not exist for that account. */
    Optional<SellerPayment> payment(String accessToken, String paymentId);

    /** @param expiresAt when the access token expires; null if unknown */
    record Tokens(String accountId, String accessToken, String refreshToken, Instant expiresAt) {

        @Override
        public String toString() {
            return "Tokens[accountId=" + accountId + "]";
        }
    }

    /**
     * @param collectorId the account that received the payment
     * @param status approved, refunded, cancelled, pending, etc.
     * @param payerDocumentType DNI or CUIT as the payer gave it; null if none
     * @param payerId the payer's account; null if unknown
     */
    record SellerPayment(
            String id,
            String collectorId,
            String status,
            BigDecimal amount,
            String currency,
            String payerDocumentType,
            String payerDocumentNumber,
            String payerEmail,
            String payerName,
            String description,
            List<Item> items,
            Instant createdAt,
            String operationType,
            String externalReference,
            String payerId) {

        public SellerPayment(String id, String collectorId, String status, BigDecimal amount, String currency,
                String payerDocumentType, String payerDocumentNumber, String payerEmail, String payerName,
                String description, List<Item> items, Instant createdAt, String operationType) {
            this(id, collectorId, status, amount, currency, payerDocumentType, payerDocumentNumber, payerEmail,
                    payerName, description, items, createdAt, operationType, null, null);
        }

        /**
         * A payment for a FisKit plan, charged with the platform's own account: the platform invoices it to the
         * subscriber, so the account's payment connection must leave it alone or it would be invoiced twice.
         */
        public boolean platformCharge() {
            return externalReference != null
                    && (externalReference.startsWith("sub:") || externalReference.startsWith("overage:"));
        }

        /** Money sent from one person to another, not a sale. */
        public boolean transfer() {
            return "money_transfer".equals(operationType);
        }

        public boolean approved() {
            return "approved".equals(status);
        }

        public boolean refunded() {
            return "refunded".equals(status) || "charged_back".equals(status);
        }
    }

    record Item(String title, BigDecimal quantity, BigDecimal unitPrice) {
    }

    /** The provider rejected the request or did not answer. */
    class SellerPaymentsException extends RuntimeException {

        private final boolean retryable;

        public SellerPaymentsException(String message, boolean retryable, Throwable cause) {
            super(message, cause);
            this.retryable = retryable;
        }

        public boolean retryable() {
            return retryable;
        }
    }
}
