package com.facturacion.application.command;

import java.util.Objects;
import java.util.UUID;

/**
 * Sesión de una persona en el dashboard, ya validada contra la base. Opera sobre ambos ambientes.
 *
 * <p>A dashboard user's session, already validated against the database. Works on both environments.
 */
public record SesionPanel(UUID tenantId, UUID usuarioId) {

    public SesionPanel {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(usuarioId, "usuarioId");
    }
}
