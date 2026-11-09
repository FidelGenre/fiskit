package com.invoicing.infrastructure.billing;

import com.invoicing.application.port.out.PaymentGatewayPort;
import java.math.BigDecimal;

/** Without an access token online payments are off; plans are changed from the admin panel. */
public class DisabledPaymentGateway implements PaymentGatewayPort {

    private static IllegalStateException off() {
        return new IllegalStateException("Online payments are not configured");
    }

    @Override
    public Checkout createSubscription(String reference, String reason, BigDecimal monthlyAmount, String payerEmail,
            String backUrl) {
        throw off();
    }

    @Override
    public Checkout createPayment(String reference, String title, BigDecimal amount, String payerEmail, String backUrl) {
        throw off();
    }

    @Override
    public ProviderSubscription subscription(String id) {
        throw off();
    }

    @Override
    public ProviderPayment payment(String id) {
        throw off();
    }

    @Override
    public ProviderPayment recurringPayment(String id) {
        throw off();
    }

    @Override
    public void changeAmount(String subscriptionId, BigDecimal monthlyAmount, String reason) {
        throw off();
    }

    @Override
    public void cancel(String subscriptionId) {
        throw off();
    }
}
