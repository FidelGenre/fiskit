package com.facturacion.infrastructure.email;

import java.util.Arrays;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/** Elige el proveedor de email según la configuración. / Picks the email provider from config. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EmailProperties.class)
public class EmailConfiguration {

    private static final Logger log = LoggerFactory.getLogger(EmailConfiguration.class);

    @Bean
    ProveedorEmail proveedorEmail(EmailProperties properties, Environment entorno,
            @Value("${app.email.resend-url:" + ResendProveedorEmail.URL_POR_DEFECTO + "}") String urlResend) {
        if (properties.provider() == EmailProperties.Proveedor.RESEND) {
            return new ResendProveedorEmail(urlResend, properties.resendApiKey(), properties.from());
        }
        if (!Arrays.asList(entorno.getActiveProfiles()).contains("local")) {
            // Fuera de local, el proveedor log significa que nadie recibe los emails
            // Outside local, the log provider means nobody receives emails
            log.warn("app.email.provider=log: los emails NO se envían. En producción usá APP_EMAIL_PROVIDER=resend.");
        }
        return new LogProveedorEmail(properties.logBody());
    }
}
