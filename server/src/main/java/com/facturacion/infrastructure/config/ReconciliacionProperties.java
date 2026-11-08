package com.facturacion.infrastructure.config;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param enabled permite apagarlo, por ejemplo en tests o en instancias que solo atienden la API
 * @param interval tiempo entre pasadas
 * @param minAge antigüedad mínima de una factura sin cambios para reconciliarla
 * @param batchSize máximo de facturas por pasada
 */
@Validated
@ConfigurationProperties("app.reconciliation")
public record ReconciliacionProperties(
        boolean enabled, @NotNull Duration interval, @NotNull Duration minAge, @Positive int batchSize) {
}
