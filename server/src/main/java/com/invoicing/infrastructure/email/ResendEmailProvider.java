package com.invoicing.infrastructure.email;

import com.invoicing.application.port.out.EmailOutboxPort.Email;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Envía con la API de Resend (POST https://api.resend.com/emails). Manda el header Idempotency-Key
 * para que un reintento no duplique el email.
 *
 * <p>Sends through the Resend API, with an Idempotency-Key header so a retry does not duplicate the
 * email.
 */
public class ResendEmailProvider implements EmailProvider {

    static final String DEFAULT_URL = "https://api.resend.com";

    private final RestClient http;
    private final String sender;

    public ResendEmailProvider(String urlBase, String apiKey, String sender) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.http = RestClient.builder()
                .baseUrl(urlBase)
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .build();
        this.sender = sender;
    }

    @Override
    public String send(Email email, String idempotencyKey) {
        Map<String, Object> body = Map.of(
                "from", sender,
                "to", List.of(email.recipient()),
                "subject", email.subject(),
                "html", email.html(),
                "text", email.text());
        try {
            Response response = http.post()
                    .uri("/emails")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Idempotency-Key", idempotencyKey)
                    .body(body)
                    .retrieve()
                    .body(Response.class);
            if (response == null || response.id() == null) {
                throw new SendFailedException("Resend no devolvió el id del email", true);
            }
            return response.id();
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            // 429 (límite) y 5xx son temporales; el resto de los 4xx (clave o remitente inválido) no
            // 429 (rate limit) and 5xx are temporary; other 4xx (bad key or sender) are not
            boolean retryable = status == 429 || status >= 500;
            throw new SendFailedException("Resend respondió " + status + ": " + truncate(e.getResponseBodyAsString()),
                    retryable);
        } catch (ResourceAccessException e) {
            throw new SendFailedException("No se pudo conectar con Resend: " + e.getMessage(), true);
        }
    }

    private static String truncate(String text) {
        return text == null ? "" : text.length() > 300 ? text.substring(0, 300) : text;
    }

    record Response(String id) {
    }
}
