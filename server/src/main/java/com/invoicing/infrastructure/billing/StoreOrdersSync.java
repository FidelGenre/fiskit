package com.invoicing.infrastructure.billing;

import com.invoicing.application.port.in.ConnectStoreUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every few minutes, invoices the paid orders of the connected stores that a lost notification may have
 * left behind. Several servers may run it at once: each order's idempotency key prevents a second invoice.
 */
@Component
public class StoreOrdersSync {

    private final ConnectStoreUseCase stores;

    public StoreOrdersSync(ConnectStoreUseCase stores) {
        this.stores = stores;
    }

    @Scheduled(fixedDelayString = "${app.stores.sync-interval:PT5M}", initialDelayString = "PT2M")
    void sync() {
        if (stores.available()) {
            stores.syncRecentOrders();
        }
    }
}
