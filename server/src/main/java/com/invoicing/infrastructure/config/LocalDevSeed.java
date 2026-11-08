package com.invoicing.infrastructure.config;

import com.invoicing.application.port.in.PlatformAdminUseCase;
import com.invoicing.application.port.out.PasswordHasherPort;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * SOLO perfil local: crea una empresa de demostración con un usuario para entrar al dashboard sin
 * registrarse, y un admin de la plataforma para el panel /admin. La contraseña es pública a propósito; este código nunca corre fuera del perfil local.
 *
 * <p>LOCAL profile ONLY: creates a demo company with a user to log into the dashboard without signing
 * up. The password is public on purpose; this code never runs outside the local profile.
 */
@Component
@Profile("local")
public class LocalDevSeed implements ApplicationRunner {

    public static final UUID DEMO_TENANT = UUID.fromString("00000000-0000-0000-0000-000000000001");
    public static final String DEMO_EMAIL = "demo@example.com";
    public static final String DEMO_PASSWORD = "demo-local-1234";
    public static final String ADMIN_EMAIL = "admin@example.com";
    public static final String ADMIN_PASSWORD = "admin-local-1234";
    private static final Logger log = LoggerFactory.getLogger(LocalDevSeed.class);

    private final JdbcClient jdbc;
    private final PasswordHasherPort hash;
    private final PlatformAdminUseCase platform;

    public LocalDevSeed(JdbcClient jdbc, PasswordHasherPort hash, PlatformAdminUseCase platform) {
        this.jdbc = jdbc;
        this.hash = hash;
        this.platform = platform;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.sql("""
                        INSERT INTO tenants (id, legal_name, contact_email)
                        VALUES (:id, 'Empresa Demo S.A.', :email)
                        ON CONFLICT (id) DO NOTHING
                        """)
                .param("id", DEMO_TENANT)
                .param("email", DEMO_EMAIL)
                .update();
        boolean exists = jdbc.sql("SELECT exists(SELECT 1 FROM users WHERE email = :email)")
                .param("email", DEMO_EMAIL)
                .query(Boolean.class)
                .single();
        if (!exists) {
            jdbc.sql("""
                            INSERT INTO users (tenant_id, email, name, password_hash, email_verified_at)
                            VALUES (:tenant, :email, 'Demo', :hash, now())
                            """)
                    .param("tenant", DEMO_TENANT)
                    .param("email", DEMO_EMAIL)
                    .param("hash", hash.hash(DEMO_PASSWORD))
                    .update();
        }
        platform.createInitialAdmin(ADMIN_EMAIL, "Admin local", ADMIN_PASSWORD);
        log.info("Usuario de demostración: {} / {} (dashboard en /login)", DEMO_EMAIL, DEMO_PASSWORD);
        log.info("Admin de la plataforma: {} / {} (panel en /admin)", ADMIN_EMAIL, ADMIN_PASSWORD);
    }
}
