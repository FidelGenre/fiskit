package com.facturacion.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.facturacion.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Alta, login, bloqueo y sesiones del dashboard contra PostgreSQL real.
 *
 * <p>Dashboard sign-up, login, lockout and sessions against a real PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CuentasIT extends PostgresIntegrationTest {

    private static final String CONTRASENIA = "contraseña-de-prueba";

    @Autowired
    private MockMvc mvc;

    @Test
    void elAltaCreaLaEmpresaYLaSesionAbreElPanel() throws Exception {
        String email = emailNuevo();
        String respuesta = registrar(email)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.account.company_name").value("Acme S.A."))
                .andExpect(jsonPath("$.account.email").value(email))
                .andExpect(jsonPath("$.expires_at").isNotEmpty())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String sesion = JsonPath.read(respuesta, "$.session_token");

        mvc.perform(get("/internal/account").header("X-Internal-Token", TOKEN_INTERNO).header("X-Session-Token", sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana"))
                .andExpect(jsonPath("$.company_name").value("Acme S.A."));

        // En la base: la contraseña con Argon2id y el token de sesión solo como hash
        try (Connection conexion = conexionAdmin(); Statement sentencia = conexion.createStatement();
                ResultSet fila = sentencia.executeQuery("""
                        SELECT u.password_hash, s.token_hash
                        FROM users u JOIN user_sessions s ON s.user_id = u.id
                        WHERE u.email = '%s'""".formatted(email))) {
            assertThat(fila.next()).isTrue();
            assertThat(fila.getString(1)).startsWith("$argon2id$").doesNotContain(CONTRASENIA);
            assertThat(new String(fila.getBytes(2), StandardCharsets.ISO_8859_1)).doesNotContain(sesion);
        }
    }

    @Test
    void unEmailRepetidoResponde409SinCrearOtraEmpresa() throws Exception {
        String email = emailNuevo();
        registrar(email).andExpect(status().isCreated());

        registrar(email.toUpperCase())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("email_taken"))
                .andExpect(jsonPath("$.error.param").value("email"));
        try (Connection conexion = conexionAdmin(); Statement sentencia = conexion.createStatement();
                ResultSet fila = sentencia.executeQuery(
                        "SELECT count(*) FROM tenants WHERE contact_email = '%s'".formatted(email))) {
            fila.next();
            assertThat(fila.getInt(1)).isEqualTo(1);
        }
    }

    @Test
    void elLoginValidaLaContraseniaYBloqueaTrasCincoFallos() throws Exception {
        String email = emailNuevo();
        registrar(email).andExpect(status().isCreated());

        login(email, CONTRASENIA).andExpect(status().isOk()).andExpect(jsonPath("$.session_token").isNotEmpty());
        for (int i = 0; i < 5; i++) {
            login(email, "incorrecta-" + i)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("invalid_credentials"));
        }
        login(email, CONTRASENIA)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("account_locked"))
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void unEmailInexistenteRespondeIgualQueUnaContraseniaIncorrecta() throws Exception {
        login(emailNuevo(), CONTRASENIA)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("invalid_credentials"))
                .andExpect(jsonPath("$.error.message").value("Email o contraseña incorrectos"));
    }

    @Test
    void cerrarSesionInvalidaElToken() throws Exception {
        String sesion = JsonPath.read(registrar(emailNuevo()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8), "$.session_token");

        mvc.perform(post("/internal/auth/logout").header("X-Internal-Token", TOKEN_INTERNO).header("X-Session-Token", sesion))
                .andExpect(status().isNoContent());

        mvc.perform(get("/internal/api-keys").header("X-Internal-Token", TOKEN_INTERNO).header("X-Session-Token", sesion))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("session_invalid"));
    }

    @Test
    void unaEmpresaSuspendidaPierdeElAcceso() throws Exception {
        String email = emailNuevo();
        String respuesta = registrar(email).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String sesion = JsonPath.read(respuesta, "$.session_token");
        String empresa = JsonPath.read(respuesta, "$.account.company_id");
        try (Connection conexion = conexionAdmin(); Statement sentencia = conexion.createStatement()) {
            sentencia.execute("UPDATE tenants SET status = 'SUSPENDED' WHERE id = '%s'".formatted(empresa));
        }

        mvc.perform(get("/internal/account").header("X-Internal-Token", TOKEN_INTERNO).header("X-Session-Token", sesion))
                .andExpect(status().isUnauthorized());
        login(email, CONTRASENIA).andExpect(status().isUnauthorized());
    }

    @Test
    void sinTokenInternoNoSePuedeRegistrar() throws Exception {
        mvc.perform(post("/internal/auth/signup").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("internal_auth_invalid"));
    }

    @Test
    void losDatosInvalidosDelAltaIndicanElCampo() throws Exception {
        mvc.perform(post("/internal/auth/signup").header("X-Internal-Token", TOKEN_INTERNO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"company_name": "Acme", "name": "Ana", "email": "ana@acme.test", "password": "corta"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("password"));
    }

    private ResultActions registrar(String email) throws Exception {
        return mvc.perform(post("/internal/auth/signup").header("X-Internal-Token", TOKEN_INTERNO).header("X-Client-Ip", ipAleatoria())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"company_name": "Acme S.A.", "name": "Ana", "email": "%s", "password": "%s"}"""
                        .formatted(email, CONTRASENIA)));
    }

    private ResultActions login(String email, String contrasenia) throws Exception {
        return mvc.perform(post("/internal/auth/login").header("X-Internal-Token", TOKEN_INTERNO).header("X-Client-Ip", ipAleatoria())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}""".formatted(email, contrasenia)));
    }

    private static String emailNuevo() {
        return UUID.randomUUID() + "@acme.test";
    }
}
