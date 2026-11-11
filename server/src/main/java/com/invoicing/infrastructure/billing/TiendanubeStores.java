package com.invoicing.infrastructure.billing;

import com.invoicing.application.port.out.SellerPaymentsPort.Item;
import com.invoicing.application.port.out.SellerPaymentsPort.SellerPaymentsException;
import com.invoicing.application.port.out.SellerPaymentsPort.Tokens;
import com.invoicing.application.port.out.StoreOrdersPort;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tiendanube seen from the stores that install the platform's app: OAuth installation, order
 * notifications and reading orders with the store's own token.
 */
public class TiendanubeStores implements StoreOrdersPort {

    private static final String AUTHORIZE_URL = "https://www.tiendanube.com/apps/%s/authorize?state=%s";
    private static final String TOKEN_URL = "https://www.tiendanube.com/apps/authorize/token";
    /** Notifications the platform needs: payments, refunds and cancellations, and the app being removed. */
    static final Set<String> EVENTS = Set.of("order/paid", "order/updated", "order/cancelled", "app/uninstalled");
    private static final JsonMapper TOKEN_READER = JsonMapper.builder().build();
    private static final ParameterizedTypeReference<Map<String, Object>> JSON =new ParameterizedTypeReference<>() {
    };
    private static final ParameterizedTypeReference<List<Map<String, Object>>> JSON_LIST = new ParameterizedTypeReference<>() {
    };

    private final RestClient api;
    private final RestClient oauth;
    private final String appId;
    private final String clientSecret;
    private final String webhookUrl;
    private final String userAgent;
    private final Clock clock;

    /**
     * @param apiUrl for example https://api.tiendanube.com/2025-03
     * @param webhookUrl where the stores send their notifications
     */
    public TiendanubeStores(String apiUrl, String appId, String clientSecret, String webhookUrl, String userAgent,
            Clock clock) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.api = RestClient.builder().baseUrl(apiUrl).requestFactory(factory).build();
        this.oauth = RestClient.builder().requestFactory(factory).build();
        this.appId = appId == null ? "" : appId.strip();
        this.clientSecret = clientSecret == null ? "" : clientSecret.strip();
        this.webhookUrl = webhookUrl;
        this.userAgent = userAgent;
        this.clock = clock;
    }

    @Override
    public boolean available() {
        return !appId.isEmpty() && !clientSecret.isEmpty();
    }

    @Override
    public String installUrl(String state) {
        return AUTHORIZE_URL.formatted(URLEncoder.encode(appId, StandardCharsets.UTF_8),
                URLEncoder.encode(state, StandardCharsets.UTF_8));
    }

    @Override
    public Tokens exchange(String code) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("client_id", appId);
        body.put("client_secret", clientSecret);
        body.put("grant_type", "authorization_code");
        body.put("code", code);
        String answer = call(() -> oauth.post().uri(TOKEN_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.USER_AGENT, userAgent)
                .body(body)
                .retrieve()
                .body(String.class));
        Map<String, Object> response = tokenAnswer(answer);
        // A rejected code still answers 200, with the reason in the body
        if (response.get("error") != null) {
            throw new SellerPaymentsException("Tiendanube rejected the code: " + text(response.get("error")) + " ("
                    + text(response.get("error_description")) + ")", false, null);
        }
        String store = text(response.get("user_id")) != null ? text(response.get("user_id")) : text(response.get("store_id"));
        String token = text(response.get("access_token"));
        if (store == null || token == null) {
            throw new SellerPaymentsException("Tiendanube did not return a store token", false, null);
        }
        return new Tokens(store, token, null, null);
    }

    @Override
    public void subscribe(String accessToken, String storeId) {
        List<Map<String, Object>> existing = call(() -> api.get().uri("/{store}/webhooks", storeId).headers(h -> authorize(h, accessToken))
                .retrieve()
                .body(JSON_LIST));
        for (String event : EVENTS) {
            boolean present = existing.stream()
                    .anyMatch(hook -> event.equals(hook.get("event")) && webhookUrl.equals(hook.get("url")));
            if (!present) {
                call(() -> api.post().uri("/{store}/webhooks", storeId).headers(h -> authorize(h, accessToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("event", event, "url", webhookUrl))
                        .retrieve()
                        .body(JSON));
            }
        }
    }

    @Override
    public Optional<StoreOrder> order(String accessToken, String storeId, String orderId) {
        if (!orderId.matches("\\d{1,20}") || !storeId.matches("\\d{1,20}")) {
            return Optional.empty();
        }
        try {
            return Optional.of(toOrder(call(() -> api.get().uri("/{store}/orders/{id}", storeId, orderId)
                    .headers(h -> authorize(h, accessToken)).retrieve().body(JSON))));
        } catch (SellerPaymentsException e) {
            if (e.getCause() instanceof RestClientResponseException response && response.getStatusCode().value() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    @Override
    public List<StoreOrder> recentOrders(String accessToken, String storeId, String paymentStatus, int hours) {
        String since = clock.instant().minus(Duration.ofHours(hours)).toString();
        try {
            List<Map<String, Object>> page = call(() -> api.get().uri(uri -> uri.path("/{store}/orders")
                    .queryParam("payment_status", paymentStatus)
                    .queryParam("updated_at_min", since)
                    .queryParam("per_page", 200)
                    .build(storeId)).headers(h -> authorize(h, accessToken)).retrieve().body(JSON_LIST));
            return page.stream().map(TiendanubeStores::toOrder).toList();
        } catch (SellerPaymentsException e) {
            // A store without orders in the window answers 404 instead of an empty list
            if (e.getCause() instanceof RestClientResponseException response && response.getStatusCode().value() == 404) {
                return List.of();
            }
            throw e;
        }
    }

    @Override
    public boolean validSignature(byte[] body, String signature) {
        if (signature == null || signature.isBlank() || clientSecret.isEmpty()) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clientSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = HexFormat.of().formatHex(mac.doFinal(body)).getBytes(StandardCharsets.US_ASCII);
            return MessageDigest.isEqual(expected,
                    signature.strip().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private void authorize(HttpHeaders headers, String accessToken) {
        // The current API reads Authorization; older versions read Authentication
        headers.set(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        headers.set("Authentication", "bearer " + accessToken);
        headers.set(HttpHeaders.USER_AGENT, userAgent);
    }

    @SuppressWarnings("unchecked")
    static StoreOrder toOrder(Map<String, Object> o) {
        Map<String, Object> customer = o.get("customer") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        String document = firstNonBlank(text(o.get("contact_identification")), text(customer.get("identification")));
        String type = text(o.get("billing_document_type"));
        List<Item> items = new ArrayList<>();
        if (o.get("products") instanceof List<?> products) {
            for (Object entry : products) {
                if (entry instanceof Map<?, ?> product) {
                    items.add(new Item(text(product.get("name")), decimal(product.get("quantity")),
                            decimal(product.get("price"))));
                }
            }
        }
        return new StoreOrder(text(o.get("id")), text(o.get("number")), text(o.get("payment_status")),
                decimal(o.get("total")), text(o.get("currency")), type == null ? null : type.toLowerCase(Locale.ROOT),
                document, firstNonBlank(text(o.get("contact_email")), text(customer.get("email"))),
                firstNonBlank(text(o.get("contact_name")), firstNonBlank(text(o.get("billing_name")),
                        text(customer.get("name")))),
                items, instant(o.get("paid_at")), "cancelled".equals(text(o.get("status"))));
    }

    /** The token endpoint answers JSON labelled text/html, so it is read as text and parsed here. */
    static Map<String, Object> tokenAnswer(String answer) {
        try {
            return TOKEN_READER.readValue(answer, new TypeReference<Map<String, Object>>() {
            });
        } catch (JacksonException e) {
            throw new SellerPaymentsException("Tiendanube answered something that is not JSON", true, null);
        }
    }

    private static <T> T call(Supplier<T> request) {
        try {
            T result = request.get();
            if (result == null) {
                throw new SellerPaymentsException("Tiendanube returned an empty answer", true, null);
            }
            return result;
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            throw new SellerPaymentsException("Tiendanube answered " + status, status == 429 || status >= 500, e);
        } catch (ResourceAccessException e) {
            throw new SellerPaymentsException("Could not reach Tiendanube", true, e);
        }
    }

    private static Instant instant(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value.toString()).toInstant();
        } catch (DateTimeParseException e) {
            try {
                // Tiendanube also writes "2026-11-11T10:00:00+0000", without the colon in the offset
                return OffsetDateTime.parse(value.toString(),
                        java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ")).toInstant();
            } catch (DateTimeParseException again) {
                return null;
            }
        }
    }

    private static String text(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number && !(value instanceof BigDecimal) && !(value instanceof Double)) {
            return Long.toString(number.longValue());
        }
        String text = value.toString().strip();
        return text.isEmpty() ? null : text;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String firstNonBlank(String a, String b) {
        return a != null ? a : b;
    }
}
