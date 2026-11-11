package com.invoicing.presentation.rest.webhook;

import com.invoicing.application.port.in.ConnectStoreUseCase;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

/**
 * Notifications from the stores that installed the platform's Tiendanube app, signed with the app's
 * secret over the raw body. Tiendanube wants an answer within 3 seconds, and issuing with the tax
 * authority can take longer, so the work runs in the background; if it fails, the periodic sync finds the
 * order again.
 */
@RestController
public class TiendanubeWebhookController {

    private static final Logger log = LoggerFactory.getLogger(TiendanubeWebhookController.class);
    private static final String SIGNATURE = "x-linkedstore-hmac-sha256";

    private final ConnectStoreUseCase stores;
    private final JsonMapper json;
    private final ExecutorService background = Executors.newVirtualThreadPerTaskExecutor();

    public TiendanubeWebhookController(ConnectStoreUseCase stores, JsonMapper json) {
        this.stores = stores;
        this.json = json;
    }

    /** Order events and app/uninstalled: {"store_id": 123, "event": "order/paid", "id": 456}. */
    @PostMapping("/webhooks/tiendanube")
    public ResponseEntity<Void> receive(@RequestBody(required = false) byte[] body,
            @RequestHeader(name = SIGNATURE, required = false) String signature) {
        Map<String, Object> event = verified(body, signature);
        if (event == null) {
            return ResponseEntity.status(401).build();
        }
        String store = text(event.get("store_id"));
        String kind = text(event.get("event"));
        String id = text(event.get("id"));
        log.info("Tiendanube notification: store {} {} {}", store, kind, id);
        if ("app/uninstalled".equals(kind)) {
            stores.forget(store);
        } else if (kind != null && kind.startsWith("order/")) {
            background.execute(() -> {
                try {
                    stores.handleOrder(store, id);
                } catch (RuntimeException e) {
                    log.warn("Could not handle order {} of store {}: {}", id, store, e.getMessage());
                }
            });
        }
        return ResponseEntity.ok().build();
    }

    /** The merchant uninstalled the app and asked to delete its data. */
    @PostMapping("/webhooks/tiendanube/store-redact")
    public ResponseEntity<Void> storeRedact(@RequestBody(required = false) byte[] body,
            @RequestHeader(name = SIGNATURE, required = false) String signature) {
        Map<String, Object> event = verified(body, signature);
        if (event == null) {
            return ResponseEntity.status(401).build();
        }
        stores.forget(text(event.get("store_id")));
        return ResponseEntity.ok().build();
    }

    /**
     * A buyer asked the store to delete their data. The platform keeps no buyer data apart from the
     * vouchers already issued, which tax law requires to keep; nothing else to delete.
     */
    @PostMapping("/webhooks/tiendanube/customers-redact")
    public ResponseEntity<Void> customersRedact(@RequestBody(required = false) byte[] body,
            @RequestHeader(name = SIGNATURE, required = false) String signature) {
        Map<String, Object> event = verified(body, signature);
        if (event == null) {
            return ResponseEntity.status(401).build();
        }
        log.info("Tiendanube customers/redact for store {}: only issued vouchers hold buyer data",
                text(event.get("store_id")));
        return ResponseEntity.ok().build();
    }

    /** A buyer asked for their data: the vouchers issued to them are in the company's dashboard. */
    @PostMapping("/webhooks/tiendanube/customers-data-request")
    public ResponseEntity<Void> customersDataRequest(@RequestBody(required = false) byte[] body,
            @RequestHeader(name = SIGNATURE, required = false) String signature) {
        Map<String, Object> event = verified(body, signature);
        if (event == null) {
            return ResponseEntity.status(401).build();
        }
        log.info("Tiendanube customers/data_request for store {}", text(event.get("store_id")));
        return ResponseEntity.ok().build();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> verified(byte[] body, String signature) {
        if (body == null || !stores.authentic(body, signature)) {
            log.warn("Tiendanube notification with an invalid signature");
            return null;
        }
        try {
            return json.readValue(body, Map.class);
        } catch (RuntimeException e) {
            return Map.of();
        }
    }

    private static String text(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return Long.toString(number.longValue());
        }
        String text = value.toString().strip();
        return text.isEmpty() ? null : text;
    }
}
