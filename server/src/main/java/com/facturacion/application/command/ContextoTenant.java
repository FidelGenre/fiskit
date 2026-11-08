package com.facturacion.application.command;

import com.facturacion.domain.certificado.Ambiente;
import java.util.Objects;
import java.util.UUID;

/** Tenant y ambiente de la petición, resueltos a partir de la API key. */
public record ContextoTenant(UUID tenantId, Ambiente ambiente) {

    public ContextoTenant {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(ambiente, "ambiente");
    }
}
