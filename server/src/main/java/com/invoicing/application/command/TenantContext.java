package com.invoicing.application.command;

import com.invoicing.domain.certificate.Environment;
import java.util.Objects;
import java.util.UUID;

/** Tenant and environment of the request, resolved from the API key. */
public record TenantContext(UUID tenantId, Environment environment) {

    public TenantContext {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(environment, "environment");
    }
}
