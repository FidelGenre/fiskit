package com.invoicing.infrastructure.config;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Platform admins.
 *
 * @param sessionDuration lifetime of an admin session; shorter than the companies' one
 * @param bootstrapEmail if set, an admin with this email is created on startup (if missing)
 * @param bootstrapName that admin's name
 * @param bootstrapPassword initial password; remove it from the environment after the first start.
 *     It never changes the password of an existing admin
 */
@Validated
@ConfigurationProperties("app.admin")
public record AdminProperties(
        @NotNull @DefaultValue("8h") Duration sessionDuration,
        String bootstrapEmail,
        @DefaultValue("Admin") String bootstrapName,
        String bootstrapPassword) {

    /** Never prints the password. */
    @Override
    public String toString() {
        return "AdminProperties[sessionDuration=" + sessionDuration + ", bootstrapEmail=" + bootstrapEmail + "]";
    }
}
