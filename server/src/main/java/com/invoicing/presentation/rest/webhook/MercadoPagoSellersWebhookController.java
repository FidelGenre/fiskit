package com.invoicing.presentation.rest.webhook;

import com.invoicing.application.port.in.ConnectPaymentsUseCase;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Payments of the companies that connected their Mercado Pago account. The notification only names the
 * account and the payment: the use case reads the payment back from Mercado Pago with that account's
 * token before issuing anything. Answers 200 once handled; Mercado Pago retries any other answer.
 */
@RestController
public class MercadoPagoSellersWebhookController {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoSellersWebhookController.class);

    private final ConnectPaymentsUseCase payments;
    private final List<String> secrets;

    public MercadoPagoSellersWebhookController(ConnectPaymentsUseCase payments,
            @Value("${app.sellers.webhook-secret:}") String secret) {
        this.payments = payments;
        this.secrets = MercadoPagoWebhookController.secrets(secret);
    }

    @PostMapping("/webhooks/mercadopago/sellers")
    public ResponseEntity<Void> receive(
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "data.id", required = false) String dataId,
            @RequestHeader(name = "x-signature", required = false) String signature,
            @RequestHeader(name = "x-request-id", required = false) String requestId,
            @RequestBody(required = false) Map<String, Object> body) {
        String kind = type != null ? type : body == null ? null : MercadoPagoWebhookController.stringOf(body.get("type"));
        String id = dataId != null ? dataId : body == null ? null
                : body.get("data") instanceof Map<?, ?> data ? MercadoPagoWebhookController.stringOf(data.get("id")) : null;
        String account = body == null ? null : MercadoPagoWebhookController.stringOf(body.get("user_id"));
        if (!"payment".equals(kind) || id == null || account == null) {
            return ResponseEntity.ok().build();
        }
        if (!secrets.isEmpty() && !MercadoPagoWebhookController.validSignature(secrets, signature, requestId, id,
                System.currentTimeMillis() / 1000)) {
            log.warn("Seller notification with an invalid signature: payment {}", id);
            return ResponseEntity.status(401).build();
        }
        log.info("Seller notification: account {} payment {}", account, id);
        payments.handleNotification(account, id);
        return ResponseEntity.ok().build();
    }
}
