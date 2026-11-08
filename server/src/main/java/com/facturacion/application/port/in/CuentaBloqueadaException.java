package com.facturacion.application.port.in;

import java.time.Duration;

/**
 * Demasiados intentos fallidos seguidos: la cuenta queda bloqueada un tiempo.
 *
 * <p>Too many consecutive failed attempts: the account is locked for a while.
 */
public class CuentaBloqueadaException extends RuntimeException {

    private final Duration restante;

    public CuentaBloqueadaException(Duration restante) {
        super("Demasiados intentos fallidos. Probá de nuevo en " + Math.max(1, restante.toMinutes()) + " minutos.");
        this.restante = restante;
    }

    public Duration restante() {
        return restante;
    }
}
