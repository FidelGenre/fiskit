package com.invoicing.application.port.out;

/**
 * Hash de contraseñas con un algoritmo lento y con sal (Argon2id en la implementación actual).
 *
 * <p>Password hashing with a slow, salted algorithm (Argon2id in the current implementation).
 */
public interface PasswordHasherPort {

    String hash(String password);

    /** @return false también si el hash está mal formado */
    boolean matches(String password, String hash);
}
