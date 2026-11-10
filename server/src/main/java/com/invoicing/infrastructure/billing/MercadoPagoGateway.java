package com.invoicing.infrastructure.billing;

import com.invoicing.application.port.out.PaymentGatewayPort;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Mercado Pago REST API: subscriptions (/preapproval), their monthly charges (/authorized_payments),
 * one-time payments (Checkout Pro preferences) and payments (/v1/payments). Amounts in pesos (ARS).
 */
public class MercadoPagoGateway implements PaymentGatewayPort {

    static final String DEFAULT_URL = "https://api.mercadopago.com";
    private static final String CURRENCY = "ARS";
    private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {
    };

    private final RestClient http;
    private final String notificationUrl;

    /** @param notificationUrl where Mercado Pago posts the notifications of one-time payments */
    public MercadoPagoGateway(String urlBase, String accessToken, String notificationUrl) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.http = RestClient.builder()
                .baseUrl(urlBase)
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .build();
        this.notificationUrl = notificationUrl;
    }

    @Override
    public Checkout createSubscription(String reference, String reason, BigDecimal monthlyAmount, String payerEmail,
            String backUrl) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("reason", reason);
        body.put("external_reference", reference);
        body.put("payer_email", payerEmail);
        body.put("auto_recurring", Map.of(
                "frequency", 1,
                "frequency_type", "months",
                "transaction_amount", monthlyAmount,
                "currency_id", CURRENCY));
        body.put("back_url", backUrl);
        body.put("status", "pending");
        Map<String, Object> created = post("/preapproval", body);
        return new Checkout(text(created, "id"), text(created, "init_point"));
    }

    @Override
    public Checkout createPayment(String reference, String title, BigDecimal amount, String payerEmail,
            String backUrl) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("items", List.of(Map.of(
                "title", title, "quantity", 1, "unit_price", amount, "currency_id", CURRENCY)));
        body.put("payer", Map.of("email", payerEmail));
        body.put("external_reference", reference);
        body.put("back_urls", Map.of("success", backUrl, "pending", backUrl, "failure", backUrl));
        body.put("auto_return", "approved");
        if (notificationUrl != null && !notificationUrl.isBlank()) {
            body.put("notification_url", notificationUrl);
        }
        Map<String, Object> created = post("/checkout/preferences", body);
        return new Checkout(text(created, "id"), text(created, "init_point"));
    }

    @Override
    public ProviderSubscription subscription(String id) {
        Map<String, Object> s = get("/preapproval/" + id);
        if (s == null) {
            return null;
        }
        return new ProviderSubscription(text(s, "id"), text(s, "external_reference"), text(s, "status"),
                instant(text(s, "next_payment_date")));
    }

    @Override
    public ProviderPayment payment(String id) {
        Map<String, Object> p = get("/v1/payments/" + id);
        if (p == null) {
            return null;
        }
        return new ProviderPayment(text(p, "id"), text(p, "external_reference"), "approved".equals(text(p, "status")),
                amount(p.get("transaction_amount")), null);
    }

    @Override
    public ProviderPayment recurringPayment(String id) {
        Map<String, Object> p = get("/authorized_payments/" + id);
        if (p == null) {
            return null;
        }
        Object payment = p.get("payment");
        String paymentStatus = payment instanceof Map<?, ?> map && map.get("status") != null
                ? map.get("status").toString() : null;
        return new ProviderPayment(text(p, "id"), text(p, "external_reference"), "approved".equals(paymentStatus),
                amount(p.get("transaction_amount")), text(p, "preapproval_id"));
    }

    @Override
    public void changeAmount(String subscriptionId, BigDecimal monthlyAmount, String reason) {
        put("/preapproval/" + subscriptionId, Map.of(
                "reason", reason,
                "auto_recurring", Map.of("transaction_amount", monthlyAmount, "currency_id", CURRENCY)));
    }

    @Override
    public void cancel(String subscriptionId) {
        put("/preapproval/" + subscriptionId, Map.of("status", "cancelled"));
    }

    private Map<String, Object> post(String path, Map<String, Object> body) {
        return http.post().uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Idempotency-Key", UUID.randomUUID().toString())
                .body(body)
                .retrieve()
                .body(JSON);
    }

    private void put(String path, Map<String, Object> body) {
        http.put().uri(path).contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity();
    }

    /**
     * @return null if Mercado Pago does not know that id or it belongs to another account (for example a
     *     notification of the test application reaching production). Rate limits are thrown to retry.
     */
    private Map<String, Object> get(String path) {
        try {
            return http.get().uri(path).retrieve().body(JSON);
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 429) {
                throw e;
            }
            return null;
        }
    }

    private static String text(Map<String, Object> json, String field) {
        Object value = json == null ? null : json.get(field);
        return value == null ? null : value.toString();
    }

    private static BigDecimal amount(Object value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
    }

    private static Instant instant(String value) {
        return value == null || value.isBlank() ? null : OffsetDateTime.parse(value).toInstant();
    }
}
