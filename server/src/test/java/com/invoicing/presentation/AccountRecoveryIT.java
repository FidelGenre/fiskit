package com.invoicing.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.invoicing.infrastructure.email.EmailSender;
import com.invoicing.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Verificación de email, recuperación de contraseña y cola de emails contra PostgreSQL real.
 *
 * <p>Email verification, password reset and the email outbox against a real PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AccountRecoveryIT extends PostgresIntegrationTest {

    private static final String PASSWORD = "contraseña-de-prueba";
    private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]+)");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private EmailSender sender;

    @Test
    void signupQueuesVerificationAndTheLinkVerifiesTheEmail() throws Exception {
        String email = newEmail();
        String session = register(email);
        account(session).andExpect(jsonPath("$.email_verified").value(false));

        // Sin verificar no se pueden crear claves live, pero sí de test
        createKey(session, "live").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("email_not_verified"));
        createKey(session, "test").andExpect(status().isCreated());

        String token = tokenOfEmail(email, "Confirmá tu email");
        internal(post("/internal/auth/verify-email"), "{\"token\": \"%s\"}".formatted(token))
                .andExpect(status().isNoContent());

        account(session).andExpect(jsonPath("$.email_verified").value(true));
        createKey(session, "live").andExpect(status().isCreated());
        // El enlace sirve una sola vez
        internal(post("/internal/auth/verify-email"), "{\"token\": \"%s\"}".formatted(token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("token_invalid"));
    }

    @Test
    void passwordResetClosesSessionsAndAllowsLoginWithTheNewOne() throws Exception {
        String email = newEmail();
        String oldSession = register(email);

        internal(post("/internal/auth/password/forgot"), "{\"email\": \"%s\"}".formatted(email.toUpperCase()))
                .andExpect(status().isAccepted());
        String token = tokenOfEmail(email, "Elegí una contraseña nueva");

        internal(post("/internal/auth/password/reset"), """
                {"token": "%s", "password": "corta"}""".formatted(token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("password"));
        internal(post("/internal/auth/password/reset"), """
                {"token": "%s", "password": "una-contraseña-nueva"}""".formatted(token))
                .andExpect(status().isNoContent());

        account(oldSession).andExpect(status().isUnauthorized());
        login(email, PASSWORD).andExpect(status().isUnauthorized());
        login(email, "una-contraseña-nueva").andExpect(status().isOk());
        assertThat(subjects(email)).anyMatch(subject -> subject.startsWith("Cambiaste tu contraseña"));
    }

    @Test
    void emailWithoutAccountRespondsTheSameAndQueuesNothing() throws Exception {
        String email = newEmail();
        internal(post("/internal/auth/password/forgot"), "{\"email\": \"%s\"}".formatted(email))
                .andExpect(status().isAccepted());
        assertThat(subjects(email)).isEmpty();
    }

    @Test
    void sendingClearsTheEmailBody() throws Exception {
        String email = newEmail();
        register(email);

        // La base es compartida entre ITs: puede haber más pendientes que un lote, así que se vacía la cola
        for (int i = 0; i < 50 && outboxStatus(email).equals("PENDING"); i++) {
            sender.sendPending();
        }

        try (Connection connection = adminConnection(); PreparedStatement query = connection.prepareStatement(
                "SELECT status, body_text, body_html, provider_id, attempts FROM email_outbox WHERE recipient = ?")) {
            query.setString(1, email);
            try (ResultSet row = query.executeQuery()) {
                assertThat(row.next()).isTrue();
                assertThat(row.getString("status")).isEqualTo("SENT");
                assertThat(row.getString("body_text")).isNull();
                assertThat(row.getString("body_html")).isNull();
                assertThat(row.getString("provider_id")).startsWith("log_");
                assertThat(row.getInt("attempts")).isEqualTo(1);
            }
        }
    }

    @Test
    void resendingVerificationInvalidatesThePreviousLink() throws Exception {
        String email = newEmail();
        String session = register(email);
        String first = tokenOfEmail(email, "Confirmá tu email");

        mvc.perform(post("/internal/account/verification-email").header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-Session-Token", session).header("X-Client-Ip", randomIp()))
                .andExpect(status().isAccepted());

        internal(post("/internal/auth/verify-email"), "{\"token\": \"%s\"}".formatted(first))
                .andExpect(status().isBadRequest());
        internal(post("/internal/auth/verify-email"), "{\"token\": \"%s\"}".formatted(tokenOfEmail(email, "Confirmá")))
                .andExpect(status().isNoContent());
    }

    private static String outboxStatus(String email) throws Exception {
        try (Connection connection = adminConnection(); PreparedStatement query = connection.prepareStatement(
                "SELECT status FROM email_outbox WHERE recipient = ?")) {
            query.setString(1, email);
            try (ResultSet row = query.executeQuery()) {
                return row.next() ? row.getString("status") : "MISSING";
            }
        }
    }

    private String register(String email) throws Exception {
        String response = internal(post("/internal/auth/signup"), """
                {"company_name": "Acme S.A.", "name": "Ana", "email": "%s", "password": "%s"}"""
                .formatted(email, PASSWORD))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(response, "$.session_token");
    }

    private ResultActions login(String email, String password) throws Exception {
        return internal(post("/internal/auth/login"), """
                {"email": "%s", "password": "%s"}""".formatted(email, password));
    }

    private ResultActions account(String session) throws Exception {
        return mvc.perform(get("/internal/account").header("X-Internal-Token", INTERNAL_TOKEN)
                .header("X-Session-Token", session));
    }

    private ResultActions createKey(String session, String environment) throws Exception {
        return mvc.perform(post("/internal/api-keys").header("X-Internal-Token", INTERNAL_TOKEN)
                .header("X-Session-Token", session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"k\", \"environment\": \"%s\"}".formatted(environment)));
    }

    private ResultActions internal(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder payload, String body)
            throws Exception {
        return mvc.perform(payload.header("X-Internal-Token", INTERNAL_TOKEN).header("X-Client-Ip", randomIp())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** Lee el enlace del último email pendiente con ese asunto, como lo abriría la persona. */
    private static String tokenOfEmail(String email, String subject) throws Exception {
        try (Connection connection = adminConnection(); PreparedStatement query = connection.prepareStatement("""
                SELECT body_text FROM email_outbox
                WHERE recipient = ? AND subject LIKE ? AND status = 'PENDING'
                ORDER BY created_at DESC LIMIT 1""")) {
            query.setString(1, email);
            query.setString(2, subject + "%");
            try (ResultSet row = query.executeQuery()) {
                assertThat(row.next()).as("email pendiente para " + email).isTrue();
                Matcher m = TOKEN.matcher(row.getString(1));
                assertThat(m.find()).isTrue();
                return m.group(1);
            }
        }
    }

    private static java.util.List<String> subjects(String email) throws Exception {
        try (Connection connection = adminConnection();
                PreparedStatement query = connection.prepareStatement("SELECT subject FROM email_outbox WHERE recipient = ?")) {
            query.setString(1, email);
            java.util.List<String> subjects = new java.util.ArrayList<>();
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    subjects.add(row.getString(1));
                }
            }
            return subjects;
        }
    }

    private static String newEmail() {
        return UUID.randomUUID() + "@acme.test";
    }
}
