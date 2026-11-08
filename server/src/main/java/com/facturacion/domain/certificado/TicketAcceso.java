package com.facturacion.domain.certificado;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** Ticket de Acceso (TA) emitido por WSAA. Token y Sign son secretos. */
public record TicketAcceso(String token, String sign, Instant generadoEn, Instant expiraEn) {

    public TicketAcceso {
        if (token == null || token.isBlank() || sign == null || sign.isBlank()) {
            throw new IllegalArgumentException("El ticket debe tener token y sign");
        }
        Objects.requireNonNull(generadoEn, "generadoEn");
        Objects.requireNonNull(expiraEn, "expiraEn");
        if (!expiraEn.isAfter(generadoEn)) {
            throw new IllegalArgumentException("El ticket debe expirar después de generarse");
        }
    }

    public boolean expirado(Instant ahora) {
        return !ahora.isBefore(expiraEn);
    }

    /** Indica si el ticket se puede usar y todavía le queda más que el margen indicado. */
    public boolean vigente(Instant ahora, Duration margen) {
        return ahora.plus(margen).isBefore(expiraEn);
    }

    @Override
    public String toString() {
        return "TicketAcceso[generadoEn=" + generadoEn + ", expiraEn=" + expiraEn + "]";
    }
}
