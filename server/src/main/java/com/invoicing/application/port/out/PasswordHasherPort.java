package com.invoicing.application.port.out;

/** Password hashing with a slow, salted algorithm (Argon2id in the current implementation). */
public interface PasswordHasherPort {

    String hash(String password);

    /** @return false also if the hash is malformed */
    boolean matches(String password, String hash);
}
