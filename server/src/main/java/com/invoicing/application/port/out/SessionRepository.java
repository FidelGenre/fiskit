package com.invoicing.application.port.out;

import com.invoicing.application.command.DashboardSession;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Dashboard sessions, keyed by the token's SHA-256. */
public interface SessionRepository {

    /** Also deletes the same user's expired or closed sessions, so the table does not grow. */
    void create(UUID userId, byte[] hashToken, Instant expires);

    /** @return empty if it does not exist, expired, was closed, or the user or company is inactive */
    Optional<DashboardSession> findValid(byte[] hashToken, Instant now);

    void revoke(byte[] hashToken);

    /** Closes all of the user's open sessions (for example, after a password change). */
    void revokeAll(UUID userId);
}
