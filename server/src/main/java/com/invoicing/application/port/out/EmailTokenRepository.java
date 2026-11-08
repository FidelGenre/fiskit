package com.invoicing.application.port.out;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Single-use links sent by email. Only the token's SHA-256 is stored. */
public interface EmailTokenRepository {

    /** Creates a new token and invalidates the same user's previous unused tokens for that purpose. */
    void create(UUID userId, Purpose purpose, byte[] hashToken, Instant expires);

    /**
     * Marks the token as used if it exists, has that purpose, was not used and has not expired. It is
     * atomic: two simultaneous requests with the same token cannot both use it.
     *
     * @return the token's user, or empty if it is not valid
     */
    Optional<UUID> consume(Purpose purpose, byte[] hashToken, Instant now);

    enum Purpose {
        VERIFY_EMAIL,
        RESET_PASSWORD
    }
}
