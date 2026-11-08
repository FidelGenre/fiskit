package com.facturacion.application.command;

import java.util.Objects;
import java.util.UUID;

/**
 * Sesión de un admin de la plataforma, ya validada contra la base. No pertenece a ninguna empresa.
 *
 * <p>A platform admin's session, already validated. It belongs to no company.
 */
public record SesionAdmin(UUID adminId) {

    public SesionAdmin {
        Objects.requireNonNull(adminId, "adminId");
    }
}
