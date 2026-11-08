package com.facturacion.application.usecase;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * Tokens opacos y aleatorios (sesiones, enlaces de email). 256 bits de entropía; el prefijo ayuda a
 * reconocerlos si aparecen en un log o un repositorio.
 *
 * <p>Opaque random tokens (sessions, email links). 256 bits of entropy; the prefix makes them
 * recognizable if they leak.
 */
final class TokensAleatorios {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int BYTES = 32;

    private TokensAleatorios() {
    }

    static String nuevo(String prefijo) {
        byte[] aleatorio = new byte[BYTES];
        RANDOM.nextBytes(aleatorio);
        return prefijo + Base64.getUrlEncoder().withoutPadding().encodeToString(aleatorio);
    }
}
