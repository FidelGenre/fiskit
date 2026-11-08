package com.invoicing.infrastructure.crypto;

import com.invoicing.application.port.out.PasswordHasherPort;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Argon2id with OWASP's minimum recommended parameters (19 MiB memory, 2 iterations, parallelism 1).
 * The output is PHC-formatted and embeds the salt and parameters, so they can be raised later without
 * invalidating existing hashes.
 */
@Component
public class Argon2PasswordHasher implements PasswordHasherPort {

    private static final int SALT_LENGTH = 16;
    private static final int HASH_LENGTH = 32;
    private static final int PARALLELISM = 1;
    private static final int MEMORY_KIB = 19 * 1024;
    private static final int ITERATIONS = 2;

    private final Argon2PasswordEncoder encoder =
            new Argon2PasswordEncoder(SALT_LENGTH, HASH_LENGTH, PARALLELISM, MEMORY_KIB, ITERATIONS);

    @Override
    public String hash(String password) {
        return encoder.encode(password);
    }

    @Override
    public boolean matches(String password, String hash) {
        try {
            return password != null && hash != null && encoder.matches(password, hash);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
