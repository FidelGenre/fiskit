package com.invoicing.application.usecase;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * Opaque random tokens (sessions, email links). 256 bits of entropy; the prefix makes them
 * recognizable if they show up in a log or a repository.
 */
final class RandomTokens {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int BYTES = 32;

    private RandomTokens() {
    }

    static String next(String prefix) {
        byte[] random = new byte[BYTES];
        RANDOM.nextBytes(random);
        return prefix + Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    }
}
