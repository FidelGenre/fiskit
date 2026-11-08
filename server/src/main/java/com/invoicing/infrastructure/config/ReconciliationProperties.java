package com.invoicing.infrastructure.config;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param enabled allows turning it off, for example in tests or in instances that only serve the API
 * @param interval time between passes
 * @param minAge minimum age of an unchanged invoice before reconciling it
 * @param batchSize maximum invoices per pass
 */
@Validated
@ConfigurationProperties("app.reconciliation")
public record ReconciliationProperties(
        boolean enabled, @NotNull Duration interval, @NotNull Duration minAge, @Positive int batchSize) {
}
