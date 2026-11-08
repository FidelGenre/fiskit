package com.invoicing.application.command;

import com.invoicing.domain.certificate.Environment;
import java.util.Objects;
import java.util.UUID;

/** Tenant y ambiente de la petición, resueltos a partir de la API key. */
public record TenantContext(UUID tenantId, Environment environment) {

    public TenantContext {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(environment, "environment");
    }
}
