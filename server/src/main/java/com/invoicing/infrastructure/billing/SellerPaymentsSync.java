package com.invoicing.infrastructure.billing;

import com.invoicing.application.port.in.ConnectPaymentsUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every couple of minutes, invoices the new payments of the connected Mercado Pago accounts. Several
 * servers may run it at once: the idempotency key of each payment prevents a second invoice.
 */
@Component
public class SellerPaymentsSync {

    private final ConnectPaymentsUseCase payments;

    public SellerPaymentsSync(ConnectPaymentsUseCase payments) {
        this.payments = payments;
    }

    @Scheduled(fixedDelayString = "${app.sellers.sync-interval:PT2M}", initialDelayString = "PT1M")
    void sync() {
        if (payments.available()) {
            payments.syncRecentPayments();
        }
    }
}
