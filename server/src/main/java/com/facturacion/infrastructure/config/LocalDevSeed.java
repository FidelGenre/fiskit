package com.facturacion.infrastructure.config;

import com.facturacion.application.port.in.AdministrarPlataformaUseCase;
import com.facturacion.application.port.out.HashContraseniaPort;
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

    public static final UUID TENANT_DEMO = UUID.fromString("00000000-0000-0000-0000-000000000001");
    public static final String EMAIL_DEMO = "demo@example.com";
    public static final String CONTRASENIA_DEMO = "demo-local-1234";
    public static final String EMAIL_ADMIN = "admin@example.com";
    public static final String CONTRASENIA_ADMIN = "admin-local-1234";
    private static final Logger log = LoggerFactory.getLogger(LocalDevSeed.class);

    private final JdbcClient jdbc;
    private final HashContraseniaPort hash;
    private final AdministrarPlataformaUseCase plataforma;

    public LocalDevSeed(JdbcClient jdbc, HashContraseniaPort hash, AdministrarPlataformaUseCase plataforma) {
        this.jdbc = jdbc;
        this.hash = hash;
        this.plataforma = plataforma;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.sql("""
                        INSERT INTO tenants (id, legal_name, contact_email)
                        VALUES (:id, 'Empresa Demo S.A.', :email)
                        ON CONFLICT (id) DO NOTHING
                        """)
                .param("id", TENANT_DEMO)
                .param("email", EMAIL_DEMO)
                .update();
        boolean existe = jdbc.sql("SELECT exists(SELECT 1 FROM users WHERE email = :email)")
                .param("email", EMAIL_DEMO)
                .query(Boolean.class)
                .single();
        if (!existe) {
            jdbc.sql("""
                            INSERT INTO users (tenant_id, email, name, password_hash, email_verified_at)
                            VALUES (:tenant, :email, 'Demo', :hash, now())
                            """)
                    .param("tenant", TENANT_DEMO)
                    .param("email", EMAIL_DEMO)
                    .param("hash", hash.hashear(CONTRASENIA_DEMO))
                    .update();
        }
        plataforma.crearAdminInicial(EMAIL_ADMIN, "Admin local", CONTRASENIA_ADMIN);
        log.info("Usuario de demostración: {} / {} (dashboard en /login)", EMAIL_DEMO, CONTRASENIA_DEMO);
        log.info("Admin de la plataforma: {} / {} (panel en /admin)", EMAIL_ADMIN, CONTRASENIA_ADMIN);
    }
}
