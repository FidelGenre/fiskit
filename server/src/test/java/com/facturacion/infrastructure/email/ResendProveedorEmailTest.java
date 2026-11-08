package com.facturacion.infrastructure.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.application.port.out.BandejaEmailPort.Email;
import com.facturacion.infrastructure.email.ProveedorEmail.EnvioFallidoException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Contra un servidor HTTP local que imita la API de Resend. / Against a local HTTP server that mimics
 * the Resend API.
 */
class ResendProveedorEmailTest {

    private static final Email EMAIL = new Email("ana@acme.com", "Hola", "texto", "<p>html</p>");

    private HttpServer servidor;
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private final AtomicReference<String> idempotencia = new AtomicReference<>();
    private final AtomicReference<String> cuerpo = new AtomicReference<>();
    private volatile int estado = 200;
    private volatile String respuesta = "{\"id\":\"re_abc\"}";

    @BeforeEach
    void iniciar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/emails", intercambio -> {
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            idempotencia.set(intercambio.getRequestHeaders().getFirst("Idempotency-Key"));
            cuerpo.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length);
            intercambio.getResponseBody().write(bytes);
            intercambio.close();
        });
        servidor.start();
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    private ResendProveedorEmail proveedor() {
        return new ResendProveedorEmail("http://127.0.0.1:" + servidor.getAddress().getPort(), "re_clave",
                "Fiskit <no-reply@fiskit.ar>");
    }

    @Test
    void enviaConLaClaveLaIdempotenciaYElRemitente() {
        assertThat(proveedor().enviar(EMAIL, "id-de-la-cola")).isEqualTo("re_abc");

        assertThat(autorizacion.get()).isEqualTo("Bearer re_clave");
        assertThat(idempotencia.get()).isEqualTo("id-de-la-cola");
        assertThat(cuerpo.get()).contains("\"from\":\"Fiskit <no-reply@fiskit.ar>\"")
                .contains("\"to\":[\"ana@acme.com\"]")
                .contains("\"subject\":\"Hola\"");
    }

    @Test
    void un429OUn5xxSeReintentan() {
        estado = 429;
        respuesta = "{\"message\":\"Too many requests\"}";
        assertThatThrownBy(() -> proveedor().enviar(EMAIL, "x"))
                .isInstanceOfSatisfying(EnvioFallidoException.class, e -> assertThat(e.reintentable()).isTrue());
        estado = 502;
        assertThatThrownBy(() -> proveedor().enviar(EMAIL, "x"))
                .isInstanceOfSatisfying(EnvioFallidoException.class, e -> assertThat(e.reintentable()).isTrue());
    }

    @Test
    void unRemitenteInvalidoNoSeReintenta() {
        estado = 403;
        respuesta = "{\"message\":\"The fiskit.ar domain is not verified\"}";
        assertThatThrownBy(() -> proveedor().enviar(EMAIL, "x"))
                .isInstanceOfSatisfying(EnvioFallidoException.class, e -> {
                    assertThat(e.reintentable()).isFalse();
                    assertThat(e.getMessage()).contains("403").contains("not verified");
                });
    }

    @Test
    void sinConexionSeReintenta() {
        ResendProveedorEmail apagado = new ResendProveedorEmail("http://127.0.0.1:1", "re_clave", "a@b.c");
        assertThatThrownBy(() -> apagado.enviar(EMAIL, "x"))
                .isInstanceOfSatisfying(EnvioFallidoException.class, e -> assertThat(e.reintentable()).isTrue());
    }
}
