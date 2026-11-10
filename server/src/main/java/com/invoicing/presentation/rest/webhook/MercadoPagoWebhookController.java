package com.invoicing.presentation.rest.webhook;

import com.invoicing.application.port.in.ManageBillingUseCase;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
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
 * Mercado Pago notifications. They only say "something changed in X": the use case reads X back from
 * the Mercado Pago API, so a forged notification cannot change a plan. The signature is checked as well
 * when a secret is configured. Several secrets can be given separated by commas: the production
 * application and the test application of Mercado Pago sign with different ones.
 *
 * <p>Answers 200 once handled; any other answer makes Mercado Pago retry later.
 */
@RestController
public class MercadoPagoWebhookController {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoWebhookController.class);
    /** A signature older than this is a replay. */
    private static final long MAX_AGE_SECONDS = 15 * 60;

    private final ManageBillingUseCase billing;
    private final java.util.List<String> secrets;

    public MercadoPagoWebhookController(ManageBillingUseCase billing,
            @Value("${app.billing.webhook-secret:}") String secret) {
        this.billing = billing;
        this.secrets = secret == null ? java.util.List.of()
                : java.util.Arrays.stream(secret.split(",")).map(String::strip).filter(x -> !x.isEmpty()).toList();
    }

    @PostMapping("/webhooks/mercadopago")
    public ResponseEntity<Void> receive(
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "data.id", required = false) String dataId,
            @RequestHeader(name = "x-signature", required = false) String signature,
            @RequestHeader(name = "x-request-id", required = false) String requestId,
            @RequestBody(required = false) Map<String, Object> body) {
        String kind = type != null ? type : body == null ? null : stringOf(body.get("type"));
        String id = dataId != null ? dataId : body == null ? null
                : body.get("data") instanceof Map<?, ?> data ? stringOf(data.get("id")) : null;
        if (kind == null || id == null) {
            return ResponseEntity.ok().build();
        }
        if (!secrets.isEmpty() && !validSignature(signature, requestId, id, System.currentTimeMillis() / 1000)) {
            log.warn("Mercado Pago notification with an invalid signature: {} {}", kind, id);
            return ResponseEntity.status(401).build();
        }
        billing.handleNotification(kind, id);
        return ResponseEntity.ok().build();
    }

    /**
     * x-signature is "ts=...,v1=...": v1 is the HMAC-SHA256 (hex) of "id:{data.id};request-id:{x-request-id};ts:{ts};".
     */
    boolean validSignature(String signature, String requestId, String id, long nowSeconds) {
        return validSignature(secrets, signature, requestId, id, nowSeconds);
    }

    /** The same check with any set of secrets, for the other Mercado Pago applications. */
    static boolean validSignature(java.util.List<String> secrets, String signature, String requestId, String id,
            long nowSeconds) {
        if (signature == null) {
            return false;
        }
        String ts = null;
        String v1 = null;
        for (String part : signature.split(",")) {
            String[] pair = part.strip().split("=", 2);
            if (pair.length == 2 && pair[0].equals("ts")) {
                ts = pair[1];
            } else if (pair.length == 2 && pair[0].equals("v1")) {
                v1 = pair[1];
            }
        }
        if (ts == null || v1 == null) {
            return false;
        }
        long seconds;
        try {
            // ts comes in milliseconds in some notifications
            long value = Long.parseLong(ts);
            seconds = value > 100_000_000_000L ? value / 1000 : value;
        } catch (NumberFormatException e) {
            return false;
        }
        if (Math.abs(nowSeconds - seconds) > MAX_AGE_SECONDS) {
            return false;
        }
        String normalizedId = id.matches("[A-Za-z0-9]+") ? id.toLowerCase(java.util.Locale.ROOT) : id;
        StringBuilder manifest = new StringBuilder("id:").append(normalizedId).append(';');
        if (requestId != null && !requestId.isBlank()) {
            manifest.append("request-id:").append(requestId).append(';');
        }
        manifest.append("ts:").append(ts).append(';');
        byte[] received;
        try {
            received = HexFormat.of().parseHex(v1);
        } catch (IllegalArgumentException e) {
            return false;
        }
        try {
            for (String secret : secrets) {
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
                byte[] expected = mac.doFinal(manifest.toString().getBytes(StandardCharsets.UTF_8));
                if (MessageDigest.isEqual(expected, received)) {
                    return true;
                }
            }
            return false;
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static java.util.List<String> secrets(String value) {
        return value == null ? java.util.List.of()
                : java.util.Arrays.stream(value.split(",")).map(String::strip).filter(x -> !x.isEmpty()).toList();
    }

    static String stringOf(Object value) {
        return value == null ? null : value.toString();
    }
}
