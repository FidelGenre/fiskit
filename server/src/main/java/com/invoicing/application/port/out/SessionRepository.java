package com.invoicing.application.port.out;

import com.invoicing.application.command.DashboardSession;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Sesiones del dashboard, identificadas por el SHA-256 del token. / Dashboard sessions, keyed by token hash. */
public interface SessionRepository {

    /** También borra las sesiones vencidas o cerradas del mismo usuario, para que la tabla no crezca. */
    void create(UUID userId, byte[] hashToken, Instant expires);

    /** @return vacío si no existe, venció, fue cerrada, o el usuario o la empresa están inactivos */
    Optional<DashboardSession> findValid(byte[] hashToken, Instant now);

    void revoke(byte[] hashToken);

    /** Cierra todas las sesiones abiertas del usuario (por ejemplo, al cambiar la contraseña). */
    void revokeAll(UUID userId);
}
