package com.invoicing.application.port.out;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Payment provider (Mercado Pago). Notifications only carry ids: every status is read back from the
 * provider, so a forged notification cannot change anything.
 */
public interface PaymentGatewayPort {

    /**
     * Creates a monthly subscription waiting for the payer to authorize it.
     *
     * @param reference our identifier, returned in every read of the subscription
     * @param backUrl where the payer returns after authorizing
     */
    Checkout createSubscription(String reference, String reason, BigDecimal monthlyAmount, String payerEmail,
            String backUrl);

    /** Creates a one-time payment. */
    Checkout createPayment(String reference, String title, BigDecimal amount, String payerEmail, String backUrl);

    /** @return null if the provider does not know that id */
    ProviderSubscription subscription(String id);

    /** @return null if the provider does not know that id */
    ProviderPayment payment(String id);

    /** A monthly charge of a subscription. @return null if the provider does not know that id */
    ProviderPayment recurringPayment(String id);

    /** The new amount applies from the next charge. */
    void changeAmount(String subscriptionId, BigDecimal monthlyAmount, String reason);

    void cancel(String subscriptionId);

    /** @param url where the payer goes to pay or authorize */
    record Checkout(String id, String url) {
    }

    /**
     * @param status authorized, pending, paused or cancelled
     * @param nextPaymentDate date of the next charge; null if there is none
     */
    record ProviderSubscription(String id, String reference, String status, Instant nextPaymentDate) {
    }

    /**
     * @param subscriptionId for a recurring charge, its subscription; otherwise null
     * @param approved the money was credited
     */
    record ProviderPayment(String id, String reference, boolean approved, BigDecimal amount, String subscriptionId) {
    }
}
