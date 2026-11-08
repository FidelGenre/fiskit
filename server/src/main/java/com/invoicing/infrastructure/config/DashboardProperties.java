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
 * @param internalToken secret shared with the dashboard server; never reaches the browser
 * @param monthlyQuota invoices included per month in the plan; informational only for now
 * @param sessionDuration lifetime of a dashboard session
 */
@Validated
@ConfigurationProperties("app.panel")
public record DashboardProperties(
        @NotBlank @Size(min = 32) String internalToken,
        @Positive long monthlyQuota,
        @NotNull @DefaultValue("7d") Duration sessionDuration) {
}
