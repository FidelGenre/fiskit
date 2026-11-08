package com.facturacion.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.facturacion.infrastructure.email.EnviadorEmails;
import com.facturacion.support.PostgresIntegrationTest;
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
class RecuperacionCuentaIT extends PostgresIntegrationTest {

    private static final String CONTRASENIA = "contraseña-de-prueba";
    private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]+)");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private EnviadorEmails enviador;

    @Test
    void elAltaEncolaLaVerificacionYElEnlaceVerificaElEmail() throws Exception {
        String email = emailNuevo();
        String sesion = registrar(email);
        cuenta(sesion).andExpect(jsonPath("$.email_verified").value(false));

        // Sin verificar no se pueden crear claves live, pero sí de test
        crearClave(sesion, "live").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("email_not_verified"));
        crearClave(sesion, "test").andExpect(status().isCreated());

        String token = tokenDelEmail(email, "Confirmá tu email");
        interno(post("/internal/auth/verify-email"), "{\"token\": \"%s\"}".formatted(token))
                .andExpect(status().isNoContent());

        cuenta(sesion).andExpect(jsonPath("$.email_verified").value(true));
        crearClave(sesion, "live").andExpect(status().isCreated());
        // El enlace sirve una sola vez
        interno(post("/internal/auth/verify-email"), "{\"token\": \"%s\"}".formatted(token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("token_invalid"));
    }

    @Test
    void restablecerLaContraseniaCierraLasSesionesYPermiteEntrarConLaNueva() throws Exception {
        String email = emailNuevo();
        String sesionVieja = registrar(email);

        interno(post("/internal/auth/password/forgot"), "{\"email\": \"%s\"}".formatted(email.toUpperCase()))
                .andExpect(status().isAccepted());
        String token = tokenDelEmail(email, "Elegí una contraseña nueva");

        interno(post("/internal/auth/password/reset"), """
                {"token": "%s", "password": "corta"}""".formatted(token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("password"));
        interno(post("/internal/auth/password/reset"), """
                {"token": "%s", "password": "una-contraseña-nueva"}""".formatted(token))
                .andExpect(status().isNoContent());

        cuenta(sesionVieja).andExpect(status().isUnauthorized());
        login(email, CONTRASENIA).andExpect(status().isUnauthorized());
        login(email, "una-contraseña-nueva").andExpect(status().isOk());
        assertThat(asuntos(email)).anyMatch(asunto -> asunto.startsWith("Cambiaste tu contraseña"));
    }

    @Test
    void unEmailSinCuentaRespondeIgualYNoEncolaNada() throws Exception {
        String email = emailNuevo();
        interno(post("/internal/auth/password/forgot"), "{\"email\": \"%s\"}".formatted(email))
                .andExpect(status().isAccepted());
        assertThat(asuntos(email)).isEmpty();
    }

    @Test
    void alEnviarseSeBorraElContenidoDelEmail() throws Exception {
        String email = emailNuevo();
        registrar(email);

        // La base es compartida entre ITs: puede haber más pendientes que un lote, así que se vacía la cola
        for (int i = 0; i < 50 && estado(email).equals("PENDING"); i++) {
            enviador.enviarPendientes();
        }

        try (Connection conexion = conexionAdmin(); PreparedStatement consulta = conexion.prepareStatement(
                "SELECT status, body_text, body_html, provider_id, attempts FROM email_outbox WHERE recipient = ?")) {
            consulta.setString(1, email);
            try (ResultSet fila = consulta.executeQuery()) {
                assertThat(fila.next()).isTrue();
                assertThat(fila.getString("status")).isEqualTo("SENT");
                assertThat(fila.getString("body_text")).isNull();
                assertThat(fila.getString("body_html")).isNull();
                assertThat(fila.getString("provider_id")).startsWith("log_");
                assertThat(fila.getInt("attempts")).isEqualTo(1);
            }
        }
    }

    @Test
    void reenviarLaVerificacionInvalidaElEnlaceAnterior() throws Exception {
        String email = emailNuevo();
        String sesion = registrar(email);
        String primero = tokenDelEmail(email, "Confirmá tu email");

        mvc.perform(post("/internal/account/verification-email").header("X-Internal-Token", TOKEN_INTERNO)
                        .header("X-Session-Token", sesion).header("X-Client-Ip", ipAleatoria()))
                .andExpect(status().isAccepted());

        interno(post("/internal/auth/verify-email"), "{\"token\": \"%s\"}".formatted(primero))
                .andExpect(status().isBadRequest());
        interno(post("/internal/auth/verify-email"), "{\"token\": \"%s\"}".formatted(tokenDelEmail(email, "Confirmá")))
                .andExpect(status().isNoContent());
    }

    private static String estado(String email) throws Exception {
        try (Connection conexion = conexionAdmin(); PreparedStatement consulta = conexion.prepareStatement(
                "SELECT status FROM email_outbox WHERE recipient = ?")) {
            consulta.setString(1, email);
            try (ResultSet fila = consulta.executeQuery()) {
                return fila.next() ? fila.getString("status") : "MISSING";
            }
        }
    }

    private String registrar(String email) throws Exception {
        String respuesta = interno(post("/internal/auth/signup"), """
                {"company_name": "Acme S.A.", "name": "Ana", "email": "%s", "password": "%s"}"""
                .formatted(email, CONTRASENIA))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(respuesta, "$.session_token");
    }

    private ResultActions login(String email, String contrasenia) throws Exception {
        return interno(post("/internal/auth/login"), """
                {"email": "%s", "password": "%s"}""".formatted(email, contrasenia));
    }

    private ResultActions cuenta(String sesion) throws Exception {
        return mvc.perform(get("/internal/account").header("X-Internal-Token", TOKEN_INTERNO)
                .header("X-Session-Token", sesion));
    }

    private ResultActions crearClave(String sesion, String ambiente) throws Exception {
        return mvc.perform(post("/internal/api-keys").header("X-Internal-Token", TOKEN_INTERNO)
                .header("X-Session-Token", sesion)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"k\", \"environment\": \"%s\"}".formatted(ambiente)));
    }

    private ResultActions interno(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder pedido, String cuerpo)
            throws Exception {
        return mvc.perform(pedido.header("X-Internal-Token", TOKEN_INTERNO).header("X-Client-Ip", ipAleatoria())
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    /** Lee el enlace del último email pendiente con ese asunto, como lo abriría la persona. */
    private static String tokenDelEmail(String email, String asunto) throws Exception {
        try (Connection conexion = conexionAdmin(); PreparedStatement consulta = conexion.prepareStatement("""
                SELECT body_text FROM email_outbox
                WHERE recipient = ? AND subject LIKE ? AND status = 'PENDING'
                ORDER BY created_at DESC LIMIT 1""")) {
            consulta.setString(1, email);
            consulta.setString(2, asunto + "%");
            try (ResultSet fila = consulta.executeQuery()) {
                assertThat(fila.next()).as("email pendiente para " + email).isTrue();
                Matcher m = TOKEN.matcher(fila.getString(1));
                assertThat(m.find()).isTrue();
                return m.group(1);
            }
        }
    }

    private static java.util.List<String> asuntos(String email) throws Exception {
        try (Connection conexion = conexionAdmin();
                PreparedStatement consulta = conexion.prepareStatement("SELECT subject FROM email_outbox WHERE recipient = ?")) {
            consulta.setString(1, email);
            java.util.List<String> asuntos = new java.util.ArrayList<>();
            try (ResultSet fila = consulta.executeQuery()) {
                while (fila.next()) {
                    asuntos.add(fila.getString(1));
                }
            }
            return asuntos;
        }
    }

    private static String emailNuevo() {
        return UUID.randomUUID() + "@acme.test";
    }
}
