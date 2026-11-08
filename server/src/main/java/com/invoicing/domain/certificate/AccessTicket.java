package com.invoicing.domain.certificate;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** Ticket de Acceso (TA) emitido por WSAA. Token y Sign son secretos. */
public record AccessTicket(String token, String sign, Instant generatedAt, Instant expiresAt) {

    public AccessTicket {
        if (token == null || token.isBlank() || sign == null || sign.isBlank()) {
            throw new IllegalArgumentException("El ticket debe tener token y sign");
        }
        Objects.requireNonNull(generatedAt, "generatedAt");
        Objects.requireNonNull(expiresAt, "expiresAt");
        if (!expiresAt.isAfter(generatedAt)) {
            throw new IllegalArgumentException("El ticket debe expirar después de generarse");
        }
    }

    public boolean expired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    /** Indica si el ticket se puede usar y todavía le queda más que el margen indicado. */
    public boolean valid(Instant now, Duration margin) {
        return now.plus(margin).isBefore(expiresAt);
    }

    @Override
    public String toString() {
        return "TicketAcceso[generadoEn=" + generatedAt + ", expiraEn=" + expiresAt + "]";
    }
}
