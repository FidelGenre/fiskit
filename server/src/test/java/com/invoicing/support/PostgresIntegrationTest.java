package com.invoicing.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Real PostgreSQL with the same role separation as production: Flyway migrates as the owner and the
 * application connects with a user subject to Row Level Security.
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
            statement.execute("CREATE ROLE invoicing_app NOLOGIN NOSUPERUSER NOBYPASSRLS");
            statement.execute("CREATE ROLE " + APP_USER + " LOGIN PASSWORD '" + APP_PASSWORD + "' IN ROLE invoicing_app");
            // Production keeps its tables in their own schema, not in public: the same here, so a function
            // that only works in public fails in the tests too
            statement.execute("CREATE SCHEMA invoicing");
            statement.execute("GRANT USAGE ON SCHEMA invoicing TO invoicing_app");
            statement.execute("ALTER ROLE " + container.getUsername() + " SET search_path = invoicing");
            statement.execute("ALTER ROLE " + APP_USER + " SET search_path = invoicing");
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
        // Every test class with its own doubles keeps its own context and pool open: small pools keep
        // them all under the container's connection limit
        entry.add("spring.datasource.hikari.maximum-pool-size", () -> "5");
        entry.add("app.crypto.kek-id", () -> "test-v1");
        entry.add("app.crypto.kek-base64", () -> TEST_KEK);
        entry.add("app.crypto.cuit-hmac-key-base64", () -> TEST_KEK);
        entry.add("app.panel.internal-token", () -> INTERNAL_TOKEN);
        // Tests run reconciliation by hand; the scheduled task would interfere with the doubles
        entry.add("app.reconciliation.enabled", () -> "false");
        // Tests send emails by hand so they can read the link before the body is deleted
        entry.add("app.email.send-interval", () -> "PT1H");
        entry.add("app.dashboard-url", () -> "https://app.fiskit.test");
        // First admin, as in a real deploy
        entry.add("app.admin.bootstrap-email", () -> ADMIN_EMAIL);
        entry.add("app.admin.bootstrap-password", () -> ADMIN_PASSWORD);
    }

    protected static final String ADMIN_EMAIL = "admin@fiskit.test";
    protected static final String ADMIN_PASSWORD = "test-admin-password";

    /** Fixed test keys (256 zero bits), never from a real environment. */
    protected static final String TEST_KEK = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";
    protected static final String INTERNAL_TOKEN = "test-internal-token-0123456789abcdef";

    /**
     * Made-up IP, different on each call: tests that create many accounts do not hit the per-IP limit,
     * which is tested separately in RateLimitsIT.
     */
    protected static String randomIp() {
        java.util.concurrent.ThreadLocalRandom random = java.util.concurrent.ThreadLocalRandom.current();
        return "10." + random.nextInt(256) + "." + random.nextInt(256) + "." + random.nextInt(1, 255);
    }

    /** Connection with full privileges, only to prepare and verify data. */
    protected static Connection adminConnection() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
