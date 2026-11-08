package com.invoicing.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.invoicing.support.PostgresIntegrationTest;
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
class AccountsIT extends PostgresIntegrationTest {

    private static final String PASSWORD = "contraseña-de-prueba";

    @Autowired
    private MockMvc mvc;

    @Test
    void signupCreatesTheCompanyAndTheSessionOpensTheDashboard() throws Exception {
        String email = newEmail();
        String response = register(email)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.account.company_name").value("Acme S.A."))
                .andExpect(jsonPath("$.account.email").value(email))
                .andExpect(jsonPath("$.expires_at").isNotEmpty())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String session = JsonPath.read(response, "$.session_token");

        mvc.perform(get("/internal/account").header("X-Internal-Token", INTERNAL_TOKEN).header("X-Session-Token", session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana"))
                .andExpect(jsonPath("$.company_name").value("Acme S.A."));

        // En la base: la contraseña con Argon2id y el token de sesión solo como hash
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement();
                ResultSet row = statement.executeQuery("""
                        SELECT u.password_hash, s.token_hash
                        FROM users u JOIN user_sessions s ON s.user_id = u.id
                        WHERE u.email = '%s'""".formatted(email))) {
            assertThat(row.next()).isTrue();
            assertThat(row.getString(1)).startsWith("$argon2id$").doesNotContain(PASSWORD);
            assertThat(new String(row.getBytes(2), StandardCharsets.ISO_8859_1)).doesNotContain(session);
        }
    }

    @Test
    void duplicateEmailReturns409WithoutCreatingAnotherCompany() throws Exception {
        String email = newEmail();
        register(email).andExpect(status().isCreated());

        register(email.toUpperCase())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("email_taken"))
                .andExpect(jsonPath("$.error.param").value("email"));
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement();
                ResultSet row = statement.executeQuery(
                        "SELECT count(*) FROM tenants WHERE contact_email = '%s'".formatted(email))) {
            row.next();
            assertThat(row.getInt(1)).isEqualTo(1);
        }
    }

    @Test
    void loginChecksThePasswordAndLocksAfterFiveFailures() throws Exception {
        String email = newEmail();
        register(email).andExpect(status().isCreated());

        login(email, PASSWORD).andExpect(status().isOk()).andExpect(jsonPath("$.session_token").isNotEmpty());
        for (int i = 0; i < 5; i++) {
            login(email, "incorrecta-" + i)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("invalid_credentials"));
        }
        login(email, PASSWORD)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("account_locked"))
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void unknownEmailRespondsLikeAWrongPassword() throws Exception {
        login(newEmail(), PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("invalid_credentials"))
                .andExpect(jsonPath("$.error.message").value("Email o contraseña incorrectos"));
    }

    @Test
    void logoutInvalidatesTheToken() throws Exception {
        String session = JsonPath.read(register(newEmail()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8), "$.session_token");

        mvc.perform(post("/internal/auth/logout").header("X-Internal-Token", INTERNAL_TOKEN).header("X-Session-Token", session))
                .andExpect(status().isNoContent());

        mvc.perform(get("/internal/api-keys").header("X-Internal-Token", INTERNAL_TOKEN).header("X-Session-Token", session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("session_invalid"));
    }

    @Test
    void suspendedCompanyLosesAccess() throws Exception {
        String email = newEmail();
        String response = register(email).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String session = JsonPath.read(response, "$.session_token");
        String company = JsonPath.read(response, "$.account.company_id");
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("UPDATE tenants SET status = 'SUSPENDED' WHERE id = '%s'".formatted(company));
        }

        mvc.perform(get("/internal/account").header("X-Internal-Token", INTERNAL_TOKEN).header("X-Session-Token", session))
                .andExpect(status().isUnauthorized());
        login(email, PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void withoutInternalTokenSignupIsRejected() throws Exception {
        mvc.perform(post("/internal/auth/signup").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("internal_auth_invalid"));
    }

    @Test
    void invalidSignupDataReportsTheField() throws Exception {
        mvc.perform(post("/internal/auth/signup").header("X-Internal-Token", INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"company_name": "Acme", "name": "Ana", "email": "ana@acme.test", "password": "corta"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("password"));
    }

    private ResultActions register(String email) throws Exception {
        return mvc.perform(post("/internal/auth/signup").header("X-Internal-Token", INTERNAL_TOKEN).header("X-Client-Ip", randomIp())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"company_name": "Acme S.A.", "name": "Ana", "email": "%s", "password": "%s"}"""
                        .formatted(email, PASSWORD)));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/internal/auth/login").header("X-Internal-Token", INTERNAL_TOKEN).header("X-Client-Ip", randomIp())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}""".formatted(email, password)));
    }

    private static String newEmail() {
        return UUID.randomUUID() + "@acme.test";
    }
}
