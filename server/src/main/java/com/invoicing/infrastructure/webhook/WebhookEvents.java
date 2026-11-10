package com.invoicing.infrastructure.webhook;

import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.InvoiceStatus;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import tools.jackson.databind.json.JsonMapper;

/**
 * Event payloads and their signature, following the Standard Webhooks specification: the receiver
 * checks the {@code webhook-signature} header with the endpoint secret.
 */
public final class WebhookEvents {

    public static final String SECRET_PREFIX = "whsec_";
    public static final String TEST_EVENT = "webhook.test";
    private static final SecureRandom RANDOM = new SecureRandom();

    private WebhookEvents() {
    }

    /** The event for an invoice that reached a final status; empty for any other status. */
    public static Optional<String> typeFor(InvoiceStatus status) {
        return switch (status) {
            case AUTHORIZED -> Optional.of("invoice.authorized");
            case REJECTED -> Optional.of("invoice.rejected");
            case FAILED -> Optional.of("invoice.failed");
            default -> Optional.empty();
        };
    }

    /** Same fields as the API response of the invoice, so the receiver can reuse its parsing. */
    public static String invoicePayload(JsonMapper json, UUID eventId, String type, Instant created, boolean live,
            Invoice invoice) {
        Map<String, Object> object = new LinkedHashMap<>();
        object.put("id", invoice.id().toString());
        object.put("object", "invoice");
        object.put("status", invoice.status().name().toLowerCase(Locale.ROOT));
        object.put("voucher_type", invoice.type().name().toLowerCase(Locale.ROOT));
        object.put("point_of_sale", invoice.pointOfSale());
        object.put("number", invoice.status() == InvoiceStatus.AUTHORIZED ? invoice.number() : null);
        object.put("cae", invoice.cae());
        object.put("cae_due_date", invoice.caeDueDate() == null ? null : invoice.caeDueDate().toString());
        object.put("authority_observations", messages(invoice.observations()));
        object.put("authority_errors", messages(invoice.errors()));
        return event(json, eventId, type, created, live, object);
    }

    /** An event with no invoice, to check the endpoint from the dashboard. */
    public static String testPayload(JsonMapper json, UUID eventId, Instant created, boolean live) {
        return event(json, eventId, TEST_EVENT, created, live, Map.of("message", "Webhook test"));
    }

    private static String event(JsonMapper json, UUID eventId, String type, Instant created, boolean live,
            Map<String, ?> object) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("id", "evt_" + eventId.toString().replace("-", ""));
        event.put("object", "event");
        event.put("type", type);
        event.put("created", created.toString());
        event.put("livemode", live);
        event.put("data", Map.of("object", object));
        return json.writeValueAsString(event);
    }

    private static List<Map<String, Object>> messages(List<AuthorityMessage> messages) {
        return messages.stream()
                .map(m -> Map.<String, Object>of("code", m.code(), "message", m.message()))
                .toList();
    }

    /** A new secret: whsec_ followed by 32 random bytes in base64. */
    public static String newSecret() {
        byte[] key = new byte[32];
        RANDOM.nextBytes(key);
        return SECRET_PREFIX + Base64.getEncoder().encodeToString(key);
    }

    /** The value of the webhook-signature header: v1,base64(HMAC-SHA256(id.timestamp.body)). */
    public static String sign(String secret, String messageId, long timestamp, String body) {
        try {
            byte[] key = Base64.getDecoder().decode(secret.substring(SECRET_PREFIX.length()));
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] signature = mac.doFinal((messageId + "." + timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
            return "v1," + Base64.getEncoder().encodeToString(signature);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }
}
