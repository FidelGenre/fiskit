package com.invoicing.infrastructure.billing;

import com.invoicing.application.port.out.SellerPaymentsPort;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Mercado Pago seen from the companies that connect their account: OAuth (authorization and tokens) and
 * reading their payments with their own token.
 */
public class MercadoPagoSellers implements SellerPaymentsPort {

    private static final String AUTH_URL = "https://auth.mercadopago.com/authorization";
    private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {
    };

    private final RestClient http;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final Clock clock;

    public MercadoPagoSellers(String apiUrl, String clientId, String clientSecret, String redirectUri, Clock clock) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.http = RestClient.builder().baseUrl(apiUrl).requestFactory(factory).build();
        this.clientId = clientId == null ? "" : clientId.strip();
        this.clientSecret = clientSecret == null ? "" : clientSecret.strip();
        this.redirectUri = redirectUri;
        this.clock = clock;
    }

    @Override
    public boolean available() {
        return !clientId.isEmpty() && !clientSecret.isEmpty();
    }

    @Override
    public String authorizationUrl(String state, String codeChallenge) {
        return AUTH_URL + "?client_id=" + encode(clientId) + "&response_type=code&state="
                + encode(state) + "&redirect_uri=" + encode(redirectUri) + "&code_challenge=" + encode(codeChallenge)
                + "&code_challenge_method=S256";
    }

    @Override
    public Tokens exchange(String code, String codeVerifier) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("grant_type", "authorization_code");
        body.put("code", code);
        body.put("code_verifier", codeVerifier);
        body.put("redirect_uri", redirectUri);
        return tokens(body);
    }

    @Override
    public Tokens refresh(String refreshToken) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("grant_type", "refresh_token");
        body.put("refresh_token", refreshToken);
        return tokens(body);
    }

    private Tokens tokens(Map<String, Object> body) {
        body.put("client_id", clientId);
        body.put("client_secret", clientSecret);
        Map<String, Object> response = call(() -> http.post().uri("/oauth/token")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JSON));
        Object expires = response.get("expires_in");
        return new Tokens(text(response.get("user_id")), text(response.get("access_token")),
                text(response.get("refresh_token")),
                expires instanceof Number seconds ? clock.instant().plusSeconds(seconds.longValue()) : null);
    }

    @Override
    public Optional<SellerPayment> payment(String accessToken, String paymentId) {
        if (!paymentId.matches("\\d{1,20}")) {
            return Optional.empty();
        }
        try {
            Map<String, Object> p = call(() -> http.get().uri("/v1/payments/{id}", paymentId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .body(JSON));
            return Optional.of(toPayment(p));
        } catch (SellerPaymentsException e) {
            if (e.getCause() instanceof RestClientResponseException response
                    && response.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                return Optional.empty();
            }
            throw e;
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<SellerPayment> recentPayments(String accessToken, int hours) {
        Map<String, Object> page = call(() -> http.get()
                .uri(uri -> uri.path("/v1/payments/search")
                        .queryParam("sort", "date_last_updated")
                        .queryParam("criteria", "desc")
                        .queryParam("range", "date_last_updated")
                        .queryParam("begin_date", "NOW-" + hours + "HOURS")
                        .queryParam("end_date", "NOW")
                        .queryParam("limit", 100)
                        .build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .body(JSON));
        List<SellerPayment> payments = new ArrayList<>();
        if (page.get("results") instanceof List<?> results) {
            for (Object result : results) {
                if (result instanceof Map<?, ?> payment) {
                    payments.add(toPayment((Map<String, Object>) payment));
                }
            }
        }
        return payments;
    }

    @SuppressWarnings("unchecked")
    static SellerPayment toPayment(Map<String, Object> p) {
        Map<String, Object> payer = p.get("payer") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        Map<String, Object> identification = payer.get("identification") instanceof Map<?, ?> m
                ? (Map<String, Object>) m : Map.of();
        Map<String, Object> additional = p.get("additional_info") instanceof Map<?, ?> m
                ? (Map<String, Object>) m : Map.of();
        Map<String, Object> additionalPayer = additional.get("payer") instanceof Map<?, ?> m
                ? (Map<String, Object>) m : Map.of();
        String first = firstNonBlank(text(payer.get("first_name")), text(additionalPayer.get("first_name")));
        String last = firstNonBlank(text(payer.get("last_name")), text(additionalPayer.get("last_name")));
        String name = first == null && last == null ? null : ((first == null ? "" : first) + " "
                + (last == null ? "" : last)).strip();
        List<Item> items = new ArrayList<>();
        if (additional.get("items") instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> item) {
                    items.add(new Item(text(item.get("title")), decimal(item.get("quantity")),
                            decimal(item.get("unit_price"))));
                }
            }
        }
        Object collector = p.get("collector_id") != null ? p.get("collector_id")
                : p.get("collector") instanceof Map<?, ?> c ? c.get("id") : null;
        return new SellerPayment(text(p.get("id")), text(collector), text(p.get("status")),
                decimal(p.get("transaction_amount")), text(p.get("currency_id")), text(identification.get("type")),
                text(identification.get("number")), text(payer.get("email")), name, text(p.get("description")),
                items, instant(p.get("date_created")), text(p.get("operation_type")), text(p.get("external_reference")),
                text(payer.get("id")));
    }

    private static Instant instant(Object value) {
        try {
            return value == null ? null : java.time.OffsetDateTime.parse(value.toString()).toInstant();
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
    }

    private static <T> T call(java.util.function.Supplier<T> request) {
        try {
            T result = request.get();
            if (result == null) {
                throw new SellerPaymentsException("Mercado Pago returned an empty answer", true, null);
            }
            return result;
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            throw new SellerPaymentsException("Mercado Pago answered " + status, status == 429 || status >= 500, e);
        } catch (ResourceAccessException e) {
            throw new SellerPaymentsException("Could not reach Mercado Pago", true, e);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String text(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number && !(value instanceof BigDecimal)) {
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
