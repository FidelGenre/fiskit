package com.invoicing.infrastructure.email;

import com.invoicing.application.port.out.EmailOutboxPort.Email;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Sends through the Resend API (POST https://api.resend.com/emails), with an Idempotency-Key header
 * so a retry does not duplicate the email.
 */
public class ResendEmailProvider implements EmailProvider {

    static final String DEFAULT_URL = "https://api.resend.com";

    private final RestClient http;
    private final String sender;
    private final String replyTo;

    /** @param replyTo address replies go to; null or blank to leave the sender */
    public ResendEmailProvider(String urlBase, String apiKey, String sender, String replyTo) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.http = RestClient.builder()
                .baseUrl(urlBase)
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .build();
        this.sender = sender;
        this.replyTo = replyTo == null || replyTo.isBlank() ? null : replyTo.strip();
    }

    @Override
    public String send(Email email, String idempotencyKey) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("from", sender);
        body.put("to", List.of(email.recipient()));
        if (email.replyTo() != null) {
            body.put("reply_to", email.replyTo());
        } else if (replyTo != null) {
            body.put("reply_to", replyTo);
        }
        body.put("subject", email.subject());
        body.put("html", email.html());
        body.put("text", email.text());
        if (email.attachment() != null) {
            body.put("attachments", List.of(Map.of("filename", email.attachment().fileName(),
                    "content", java.util.Base64.getEncoder().encodeToString(email.attachment().content()))));
        }
        try {
            Response response = http.post()
                    .uri("/emails")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Idempotency-Key", idempotencyKey)
                    .body(body)
                    .retrieve()
                    .body(Response.class);
            if (response == null || response.id() == null) {
                throw new SendFailedException("Resend did not return the email id", true);
            }
            return response.id();
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            // 429 (rate limit) and 5xx are temporary; other 4xx (bad key or sender) are not
            boolean retryable = status == 429 || status >= 500;
            throw new SendFailedException("Resend responded " + status + ": " + truncate(e.getResponseBodyAsString()),
                    retryable);
        } catch (ResourceAccessException e) {
            throw new SendFailedException("Could not connect to Resend: " + e.getMessage(), true);
        }
    }

    private static String truncate(String text) {
        return text == null ? "" : text.length() > 300 ? text.substring(0, 300) : text;
    }

    record Response(String id) {
    }
}
