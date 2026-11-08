package com.facturacion.infrastructure.email;

import com.facturacion.application.port.out.BandejaEmailPort.Email;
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
public class ResendProveedorEmail implements ProveedorEmail {

    static final String URL_POR_DEFECTO = "https://api.resend.com";

    private final RestClient http;
    private final String remitente;

    public ResendProveedorEmail(String urlBase, String apiKey, String remitente) {
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        fabrica.setReadTimeout(Duration.ofSeconds(15));
        this.http = RestClient.builder()
                .baseUrl(urlBase)
                .requestFactory(fabrica)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .build();
        this.remitente = remitente;
    }

    @Override
    public String enviar(Email email, String claveIdempotencia) {
        Map<String, Object> cuerpo = Map.of(
                "from", remitente,
                "to", List.of(email.para()),
                "subject", email.asunto(),
                "html", email.html(),
                "text", email.texto());
        try {
            Respuesta respuesta = http.post()
                    .uri("/emails")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Idempotency-Key", claveIdempotencia)
                    .body(cuerpo)
                    .retrieve()
                    .body(Respuesta.class);
            if (respuesta == null || respuesta.id() == null) {
                throw new EnvioFallidoException("Resend no devolvió el id del email", true);
            }
            return respuesta.id();
        } catch (RestClientResponseException e) {
            int estado = e.getStatusCode().value();
            // 429 (límite) y 5xx son temporales; el resto de los 4xx (clave o remitente inválido) no
            // 429 (rate limit) and 5xx are temporary; other 4xx (bad key or sender) are not
            boolean reintentable = estado == 429 || estado >= 500;
            throw new EnvioFallidoException("Resend respondió " + estado + ": " + recortar(e.getResponseBodyAsString()),
                    reintentable);
        } catch (ResourceAccessException e) {
            throw new EnvioFallidoException("No se pudo conectar con Resend: " + e.getMessage(), true);
        }
    }

    private static String recortar(String texto) {
        return texto == null ? "" : texto.length() > 300 ? texto.substring(0, 300) : texto;
    }

    record Respuesta(String id) {
    }
}
