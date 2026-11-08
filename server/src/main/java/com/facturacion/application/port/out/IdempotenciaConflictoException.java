package com.facturacion.application.port.out;

/** La clave de idempotencia ya se usó con otros datos. */
public class IdempotenciaConflictoException extends RuntimeException {

    public IdempotenciaConflictoException(String idempotencyKey) {
        super("La clave de idempotencia '" + idempotencyKey + "' ya se usó con otros datos");
    }
}
