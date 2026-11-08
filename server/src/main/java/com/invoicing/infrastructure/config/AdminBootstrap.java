package com.invoicing.infrastructure.config;

import com.invoicing.application.port.in.PlatformAdminUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Creates the first platform admin from APP_ADMIN_EMAIL and APP_ADMIN_PASSWORD. There is no other way
 * to create admins: public sign-up only creates companies. An existing admin is never modified, so
 * restarting or redeploying does not change their password.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final PlatformAdminUseCase platform;
    private final AdminProperties properties;

    public AdminBootstrap(PlatformAdminUseCase platform, AdminProperties properties) {
        this.platform = platform;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = properties.bootstrapEmail();
        if (email == null || email.isBlank()) {
            return;
        }
        if (properties.bootstrapPassword() == null || properties.bootstrapPassword().isBlank()) {
            log.info("APP_ADMIN_EMAIL is set without APP_ADMIN_PASSWORD: no admin is created");
            return;
        }
        if (platform.createInitialAdmin(email, properties.bootstrapName(), properties.bootstrapPassword())) {
            log.info("Platform admin created: {}. You can now remove APP_ADMIN_PASSWORD from the environment.", email);
        }
    }
}
