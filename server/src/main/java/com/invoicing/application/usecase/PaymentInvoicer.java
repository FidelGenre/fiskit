package com.invoicing.application.usecase;

import java.math.BigDecimal;
import java.util.UUID;

/** Told of each new approved payment of a subscriber, to invoice it. Must never fail the billing flow. */
@FunctionalInterface
public interface PaymentInvoicer {

    PaymentInvoicer NONE = (tenantId, paymentId, amount, description) -> {
    };

    /** @param description what was paid, as it goes on the invoice */
    void paid(UUID tenantId, String paymentId, BigDecimal amount, String description);
}
