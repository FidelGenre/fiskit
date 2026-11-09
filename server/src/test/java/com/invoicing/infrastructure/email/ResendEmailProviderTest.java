package com.invoicing.infrastructure.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.port.out.EmailOutboxPort.Email;
import com.invoicing.infrastructure.email.EmailProvider.SendFailedException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Against a local HTTP server that mimics the Resend API. */
class ResendEmailProviderTest {

    private static final Email EMAIL = new Email("ana@acme.com", "Hello", "text", "<p>html</p>");

    private HttpServer server;
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> idempotency = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String response = "{\"id\":\"re_abc\"}";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/emails", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            idempotency.set(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private ResendEmailProvider provider() {
        return new ResendEmailProvider("http://127.0.0.1:" + server.getAddress().getPort(), "re_key",
                "Fiskit <no-reply@fiskit.com.ar>", "help@acme.com");
    }

    @Test
    void sendsWithTheKeyIdempotencyAndSender() {
        assertThat(provider().send(EMAIL, "queue-id")).isEqualTo("re_abc");

        assertThat(authorization.get()).isEqualTo("Bearer re_key");
        assertThat(idempotency.get()).isEqualTo("queue-id");
        assertThat(body.get()).contains("\"from\":\"Fiskit <no-reply@fiskit.com.ar>\"")
                .contains("\"to\":[\"ana@acme.com\"]")
                .contains("\"reply_to\":\"help@acme.com\"")
                .contains("\"subject\":\"Hello\"");
    }

    @Test
    void withoutReplyToTheFieldIsLeftOut() {
        new ResendEmailProvider("http://127.0.0.1:" + server.getAddress().getPort(), "re_key", "a@b.c", " ")
                .send(EMAIL, "x");
        assertThat(body.get()).doesNotContain("reply_to");
    }

    @Test
    void a429OrA5xxIsRetried() {
        status = 429;
        response = "{\"message\":\"Too many requests\"}";
        assertThatThrownBy(() -> provider().send(EMAIL, "x"))
                .isInstanceOfSatisfying(SendFailedException.class, e -> assertThat(e.retryable()).isTrue());
        status = 502;
        assertThatThrownBy(() -> provider().send(EMAIL, "x"))
                .isInstanceOfSatisfying(SendFailedException.class, e -> assertThat(e.retryable()).isTrue());
    }

    @Test
    void invalidSenderIsNotRetried() {
        status = 403;
        response = "{\"message\":\"The fiskit.com.ar domain is not verified\"}";
        assertThatThrownBy(() -> provider().send(EMAIL, "x"))
                .isInstanceOfSatisfying(SendFailedException.class, e -> {
                    assertThat(e.retryable()).isFalse();
                    assertThat(e.getMessage()).contains("403").contains("not verified");
                });
    }

    @Test
    void connectionFailureIsRetried() {
        ResendEmailProvider down = new ResendEmailProvider("http://127.0.0.1:1", "re_key", "a@b.c", null);
        assertThatThrownBy(() -> down.send(EMAIL, "x"))
                .isInstanceOfSatisfying(SendFailedException.class, e -> assertThat(e.retryable()).isTrue());
    }
}
