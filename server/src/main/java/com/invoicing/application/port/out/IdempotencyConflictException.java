package com.invoicing.application.port.out;

/** The idempotency key was already used with other data. */
public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(String idempotencyKey) {
        super("La clave de idempotencia '" + idempotencyKey + "' ya se usó con otros datos");
    }
}
