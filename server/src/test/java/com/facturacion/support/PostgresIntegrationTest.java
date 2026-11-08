package com.facturacion.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostgreSQL real con la misma separación de roles que producción: Flyway migra como dueño y la
 * aplicación se conecta con un usuario sujeto a Row Level Security.
 */
public abstract class PostgresIntegrationTest {

    protected static final String APP_USER = "app_login";
    protected static final String APP_PASSWORD = "app_password";

    private static final PostgreSQLContainer POSTGRES = iniciar();

    private static PostgreSQLContainer iniciar() {
        PostgreSQLContainer contenedor = new PostgreSQLContainer("postgres:18-alpine");
        contenedor.start();
        try (Connection conexion = DriverManager.getConnection(
                        contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
                Statement sentencia = conexion.createStatement()) {
            sentencia.execute("CREATE ROLE facturacion_app NOLOGIN NOSUPERUSER NOBYPASSRLS");
            sentencia.execute("CREATE ROLE " + APP_USER + " LOGIN PASSWORD '" + APP_PASSWORD + "' IN ROLE facturacion_app");
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        return contenedor;
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", () -> APP_USER);
        registro.add("spring.datasource.password", () -> APP_PASSWORD);
        registro.add("spring.flyway.user", POSTGRES::getUsername);
        registro.add("spring.flyway.password", POSTGRES::getPassword);
        registro.add("app.crypto.kek-id", () -> "test-v1");
        registro.add("app.crypto.kek-base64", () -> KEK_DE_PRUEBA);
        registro.add("app.crypto.cuit-hmac-key-base64", () -> KEK_DE_PRUEBA);
        registro.add("app.panel.internal-token", () -> TOKEN_INTERNO);
        // Los tests ejecutan la reconciliación a mano; la tarea programada interferiría con los dobles
        registro.add("app.reconciliation.enabled", () -> "false");
        // Los tests envían los emails a mano (EnviadorEmails); así leen el enlace antes de que se borre
        // Tests send emails by hand so they can read the link before the body is deleted
        registro.add("app.email.send-interval", () -> "PT1H");
        registro.add("app.dashboard-url", () -> "https://app.fiskit.test");
        // Primer admin, como en un despliegue real / First admin, as in a real deploy
        registro.add("app.admin.bootstrap-email", () -> EMAIL_ADMIN);
        registro.add("app.admin.bootstrap-password", () -> CONTRASENIA_ADMIN);
    }

    protected static final String EMAIL_ADMIN = "admin@fiskit.test";
    protected static final String CONTRASENIA_ADMIN = "contraseña-admin-de-prueba";

    /** Claves fijas de prueba (256 bits en cero), nunca de un entorno real. */
    protected static final String KEK_DE_PRUEBA = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";
    protected static final String TOKEN_INTERNO = "token-interno-de-prueba-0123456789abcdef";

    /**
     * IP inventada y distinta en cada llamada: los tests que crean muchas cuentas no chocan con el
     * límite por IP, que se prueba aparte en LimitesUsoIT.
     */
    protected static String ipAleatoria() {
        java.util.concurrent.ThreadLocalRandom azar = java.util.concurrent.ThreadLocalRandom.current();
        return "10." + azar.nextInt(256) + "." + azar.nextInt(256) + "." + azar.nextInt(1, 255);
    }

    /** Conexión con privilegios totales, solo para preparar y verificar datos. */
    protected static Connection conexionAdmin() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
