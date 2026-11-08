package com.facturacion.presentation;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.facturacion.support.PostgresIntegrationTest;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Límites de uso contra PostgreSQL real, con límites bajos para poder superarlos.
 *
 * <p>Rate limits against a real PostgreSQL, with low limits so they can be exceeded.
 */
@SpringBootTest
@AutoConfigureMockMvc
class LimitesUsoIT extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mvc;

    /** Límites bajos para poder superarlos en pocos pedidos. */
    @DynamicPropertySource
    static void limitesBajos(DynamicPropertyRegistry registro) {
        registro.add("app.rate-limits.api-test", () -> "3");
        registro.add("app.rate-limits.login-per-ip", () -> "2");
        registro.add("app.rate-limits.signup-per-ip", () -> "1");
    }

    @Test
    void laApiPublicaInformaElLimiteYRespondeTooManyRequestsAlSuperarlo() throws Exception {
        String clave = crearEmpresaConClave();

        for (int restante = 2; restante >= 0; restante--) {
            mvc.perform(get("/v1/invoices/" + UUID.randomUUID()).header("Authorization", "Bearer " + clave))
                    .andExpect(status().isNotFound())
                    .andExpect(header().string("X-RateLimit-Limit", "3"))
                    .andExpect(header().string("X-RateLimit-Remaining", Integer.toString(restante)))
                    .andExpect(header().exists("X-RateLimit-Reset"));
        }
        mvc.perform(get("/v1/invoices/" + UUID.randomUUID()).header("Authorization", "Bearer " + clave))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.error.type").value("rate_limit_error"))
                .andExpect(jsonPath("$.error.code").value("rate_limited"));

        // Otra empresa no se ve afectada / Another company is not affected
        mvc.perform(get("/v1/invoices/" + UUID.randomUUID()).header("Authorization", "Bearer " + crearEmpresaConClave()))
                .andExpect(status().isNotFound());
    }

    @Test
    void elLoginSeLimitaPorIp() throws Exception {
        String ip = "10.0.0." + (int) (Math.random() * 250);
        login(ip).andExpect(status().isUnauthorized());
        login(ip).andExpect(status().isUnauthorized());
        login(ip)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.error.code").value("rate_limited"));
        // Desde otra IP sigue respondiendo normalmente
        login(ip + "1").andExpect(status().isUnauthorized());
    }

    @Test
    void elAltaSeLimitaPorIp() throws Exception {
        String ip = "10.1.0." + (int) (Math.random() * 250);
        alta(ip).andExpect(status().isCreated());
        alta(ip).andExpect(status().isTooManyRequests());
    }

    private ResultActions login(String ip) throws Exception {
        return mvc.perform(post("/internal/auth/login").header("X-Internal-Token", TOKEN_INTERNO)
                .header("X-Client-Ip", ip)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"nadie@acme.test\", \"password\": \"no-importa-123\"}"));
    }

    private ResultActions alta(String ip) throws Exception {
        return mvc.perform(post("/internal/auth/signup").header("X-Internal-Token", TOKEN_INTERNO)
                .header("X-Client-Ip", ip)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"company_name": "Acme", "name": "Ana", "email": "%s@acme.test", "password": "contraseña-larga"}"""
                        .formatted(UUID.randomUUID())));
    }

    /** Crea una empresa con una API key de test y devuelve la clave. */
    private static String crearEmpresaConClave() throws Exception {
        UUID tenant = UUID.randomUUID();
        String clave = "sk_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection conexion = conexionAdmin()) {
            try (Statement sentencia = conexion.createStatement()) {
                sentencia.execute("INSERT INTO tenants (id, legal_name, contact_email) VALUES ('%s', 'T', 't@t')"
                        .formatted(tenant));
            }
            try (PreparedStatement insert = conexion.prepareStatement("""
                    INSERT INTO api_keys (tenant_id, name, environment, key_prefix, key_hash)
                    VALUES (?, 'k', 'TEST', ?, ?)""")) {
                insert.setObject(1, tenant);
                insert.setString(2, clave.substring(0, 12));
                insert.setBytes(3, MessageDigest.getInstance("SHA-256").digest(clave.getBytes(StandardCharsets.UTF_8)));
                insert.executeUpdate();
            }
        }
        return clave;
    }
}
