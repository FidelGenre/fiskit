package com.facturacion.infrastructure.config;

import com.facturacion.application.port.in.AdministrarPlataformaUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Crea el primer admin de la plataforma a partir de APP_ADMIN_EMAIL y APP_ADMIN_PASSWORD. No hay
 * otra forma de crear admins: el alta pública solo crea empresas. Si el admin ya existe no lo toca,
 * así reiniciar o desplegar de nuevo no cambia su contraseña.
 *
 * <p>Creates the first platform admin from APP_ADMIN_EMAIL and APP_ADMIN_PASSWORD. Public sign-up
 * only creates companies. An existing admin is never modified.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AdministrarPlataformaUseCase plataforma;
    private final AdminProperties properties;

    public AdminBootstrap(AdministrarPlataformaUseCase plataforma, AdminProperties properties) {
        this.plataforma = plataforma;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = properties.bootstrapEmail();
        if (email == null || email.isBlank()) {
            return;
        }
        if (properties.bootstrapPassword() == null || properties.bootstrapPassword().isBlank()) {
            log.info("APP_ADMIN_EMAIL está configurado sin APP_ADMIN_PASSWORD: no se crea ningún admin");
            return;
        }
        if (plataforma.crearAdminInicial(email, properties.bootstrapName(), properties.bootstrapPassword())) {
            log.info("Admin de la plataforma creado: {}. Ya podés quitar APP_ADMIN_PASSWORD del entorno.", email);
        }
    }
}
