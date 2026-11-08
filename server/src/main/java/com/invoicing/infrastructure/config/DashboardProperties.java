package com.invoicing.infrastructure.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * @param internalToken secreto compartido con el servidor del dashboard; nunca llega al navegador
 *     (secret shared with the dashboard server; never reaches the browser)
 * @param monthlyQuota facturas incluidas por mes en el plan; hoy solo se informa, no se aplica
 *     (invoices included per month; informational only for now)
 * @param sessionDuration vida de una sesión del dashboard (lifetime of a dashboard session)
 */
@Validated
@ConfigurationProperties("app.panel")
public record DashboardProperties(
        @NotBlank @Size(min = 32) String internalToken,
        @Positive long monthlyQuota,
        @NotNull @DefaultValue("7d") Duration sessionDuration) {
}
