package com.facturacion.application.port.out;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Enlaces de un solo uso que se mandan por email. Se guarda solo el SHA-256 del token.
 *
 * <p>Single-use links sent by email. Only the token's SHA-256 is stored.
 */
public interface TokenEmailRepository {

    /** Crea un token nuevo e invalida los anteriores sin usar del mismo usuario y propósito. */
    void crear(UUID usuarioId, Proposito proposito, byte[] hashToken, Instant expira);

    /**
     * Marca el token como usado si existe, es de ese propósito, no se usó y no venció. Es atómico: dos
     * pedidos simultáneos con el mismo token no pueden usarlo los dos.
     *
     * @return el usuario del token, o vacío si no es válido
     */
    Optional<UUID> consumir(Proposito proposito, byte[] hashToken, Instant ahora);

    enum Proposito {
        VERIFICAR_EMAIL,
        RESTABLECER_CONTRASENIA
    }
}
