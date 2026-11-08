package com.facturacion.infrastructure.crypto;

import com.facturacion.application.port.out.HashContraseniaPort;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Argon2id con los parámetros mínimos que recomienda OWASP (19 MiB de memoria, 2 iteraciones,
 * paralelismo 1). El resultado está en formato PHC e incluye la sal y los parámetros, así se pueden
 * subir más adelante sin invalidar los hashes existentes.
 *
 * <p>Argon2id with OWASP's minimum recommended parameters (19 MiB memory, 2 iterations,
 * parallelism 1). The output is PHC-formatted and embeds salt and parameters, so they can be raised
 * later without invalidating existing hashes.
 */
@Component
public class Argon2HashContrasenia implements HashContraseniaPort {

    private static final int LARGO_SAL = 16;
    private static final int LARGO_HASH = 32;
    private static final int PARALELISMO = 1;
    private static final int MEMORIA_KIB = 19 * 1024;
    private static final int ITERACIONES = 2;

    private final Argon2PasswordEncoder encoder =
            new Argon2PasswordEncoder(LARGO_SAL, LARGO_HASH, PARALELISMO, MEMORIA_KIB, ITERACIONES);

    @Override
    public String hashear(String contrasenia) {
        return encoder.encode(contrasenia);
    }

    @Override
    public boolean coincide(String contrasenia, String hash) {
        try {
            return contrasenia != null && hash != null && encoder.matches(contrasenia, hash);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
