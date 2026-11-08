package com.invoicing.support;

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

    private static final PostgreSQLContainer POSTGRES = start();

    private static PostgreSQLContainer start() {
        PostgreSQLContainer container = new PostgreSQLContainer("postgres:18-alpine");
        container.start();
        try (Connection connection = DriverManager.getConnection(
                        container.getJdbcUrl(), container.getUsername(), container.getPassword());
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE ROLE facturacion_app NOLOGIN NOSUPERUSER NOBYPASSRLS");
            statement.execute("CREATE ROLE " + APP_USER + " LOGIN PASSWORD '" + APP_PASSWORD + "' IN ROLE facturacion_app");
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        return container;
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry entry) {
        entry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        entry.add("spring.datasource.username", () -> APP_USER);
        entry.add("spring.datasource.password", () -> APP_PASSWORD);
        entry.add("spring.flyway.user", POSTGRES::getUsername);
        entry.add("spring.flyway.password", POSTGRES::getPassword);
        entry.add("app.crypto.kek-id", () -> "test-v1");
        entry.add("app.crypto.kek-base64", () -> TEST_KEK);
        entry.add("app.crypto.cuit-hmac-key-base64", () -> TEST_KEK);
        entry.add("app.panel.internal-token", () -> INTERNAL_TOKEN);
        // Los tests ejecutan la reconciliación a mano; la tarea programada interferiría con los dobles
        entry.add("app.reconciliation.enabled", () -> "false");
        // Los tests envían los emails a mano (EnviadorEmails); así leen el enlace antes de que se borre
        // Tests send emails by hand so they can read the link before the body is deleted
        entry.add("app.email.send-interval", () -> "PT1H");
        entry.add("app.dashboard-url", () -> "https://app.fiskit.test");
        // Primer admin, como en un despliegue real / First admin, as in a real deploy
        entry.add("app.admin.bootstrap-email", () -> ADMIN_EMAIL);
        entry.add("app.admin.bootstrap-password", () -> ADMIN_PASSWORD);
    }

    protected static final String ADMIN_EMAIL = "admin@fiskit.test";
    protected static final String ADMIN_PASSWORD = "contraseña-admin-de-prueba";

    /** Claves fijas de prueba (256 bits en cero), nunca de un entorno real. */
    protected static final String TEST_KEK = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";
    protected static final String INTERNAL_TOKEN = "token-interno-de-prueba-0123456789abcdef";

    /**
     * IP inventada y distinta en cada llamada: los tests que crean muchas cuentas no chocan con el
     * límite por IP, que se prueba aparte en LimitesUsoIT.
     */
    protected static String randomIp() {
        java.util.concurrent.ThreadLocalRandom random = java.util.concurrent.ThreadLocalRandom.current();
        return "10." + random.nextInt(256) + "." + random.nextInt(256) + "." + random.nextInt(1, 255);
    }

    /** Conexión con privilegios totales, solo para preparar y verificar datos. */
    protected static Connection adminConnection() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
