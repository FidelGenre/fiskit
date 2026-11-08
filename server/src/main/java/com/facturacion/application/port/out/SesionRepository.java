package com.facturacion.application.port.out;

import com.facturacion.application.command.SesionPanel;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Sesiones del dashboard, identificadas por el SHA-256 del token. / Dashboard sessions, keyed by token hash. */
public interface SesionRepository {

    /** También borra las sesiones vencidas o cerradas del mismo usuario, para que la tabla no crezca. */
    void crear(UUID usuarioId, byte[] hashToken, Instant expira);

    /** @return vacío si no existe, venció, fue cerrada, o el usuario o la empresa están inactivos */
    Optional<SesionPanel> buscarVigente(byte[] hashToken, Instant ahora);

    void revocar(byte[] hashToken);

    /** Cierra todas las sesiones abiertas del usuario (por ejemplo, al cambiar la contraseña). */
    void revocarTodas(UUID usuarioId);
}
