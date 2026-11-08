package com.invoicing.application.port.out;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Enlaces de un solo uso que se mandan por email. Se guarda solo el SHA-256 del token.
 *
 * <p>Single-use links sent by email. Only the token's SHA-256 is stored.
 */
public interface EmailTokenRepository {

    /** Crea un token nuevo e invalida los anteriores sin usar del mismo usuario y propósito. */
    void create(UUID userId, Purpose purpose, byte[] hashToken, Instant expires);

    /**
     * Marca el token como usado si existe, es de ese propósito, no se usó y no venció. Es atómico: dos
     * pedidos simultáneos con el mismo token no pueden usarlo los dos.
     *
     * @return el usuario del token, o vacío si no es válido
     */
    Optional<UUID> consume(Purpose purpose, byte[] hashToken, Instant now);

    enum Purpose {
        VERIFY_EMAIL,
        RESET_PASSWORD
    }
}
