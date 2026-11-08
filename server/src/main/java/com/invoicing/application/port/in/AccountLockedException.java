package com.invoicing.application.port.in;

import java.time.Duration;

/** Too many consecutive failed attempts: the account is locked for a while. */
public class AccountLockedException extends RuntimeException {

    private final Duration remaining;

    public AccountLockedException(Duration remaining) {
        super("Demasiados intentos fallidos. Probá de nuevo en " + Math.max(1, remaining.toMinutes()) + " minutos.");
        this.remaining = remaining;
    }

    public Duration remaining() {
        return remaining;
    }
}
