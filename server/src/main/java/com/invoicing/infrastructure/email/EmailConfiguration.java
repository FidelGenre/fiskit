package com.invoicing.infrastructure.email;

import java.util.Arrays;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/** Picks the email provider from configuration. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EmailProperties.class)
public class EmailConfiguration {

    private static final Logger log = LoggerFactory.getLogger(EmailConfiguration.class);

    @Bean
    EmailProvider emailProvider(EmailProperties properties, Environment environment,
            @Value("${app.email.resend-url:" + ResendEmailProvider.DEFAULT_URL + "}") String urlResend) {
        if (properties.provider() == EmailProperties.Provider.RESEND) {
            return new ResendEmailProvider(urlResend, properties.resendApiKey(), properties.from(),
                    properties.replyTo());
        }
        if (!Arrays.asList(environment.getActiveProfiles()).contains("local")) {
            // Outside local, the log provider means nobody receives emails
            log.warn("app.email.provider=log: emails are NOT sent. In production use APP_EMAIL_PROVIDER=resend.");
        }
        return new LogEmailProvider(properties.logBody());
    }
}
