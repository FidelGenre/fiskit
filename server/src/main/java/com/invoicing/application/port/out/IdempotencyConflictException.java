package com.invoicing.application.port.out;

/** La clave de idempotencia ya se usó con otros datos. */
public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(String idempotencyKey) {
        super("La clave de idempotencia '" + idempotencyKey + "' ya se usó con otros datos");
    }
}
