package com.invoicing.domain.certificate;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** Access Ticket (TA) issued by WSAA. Token and Sign are secrets. */
public record AccessTicket(String token, String sign, Instant generatedAt, Instant expiresAt) {

    public AccessTicket {
        if (token == null || token.isBlank() || sign == null || sign.isBlank()) {
            throw new IllegalArgumentException("The ticket must have a token and a sign");
        }
        Objects.requireNonNull(generatedAt, "generatedAt");
        Objects.requireNonNull(expiresAt, "expiresAt");
        if (!expiresAt.isAfter(generatedAt)) {
            throw new IllegalArgumentException("The ticket must expire after it is generated");
        }
    }

    public boolean expired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    /** Whether the ticket can be used and still has more than the given margin left. */
    public boolean valid(Instant now, Duration margin) {
        return now.plus(margin).isBefore(expiresAt);
    }

    @Override
    public String toString() {
        return "AccessTicket[generatedAt=" + generatedAt + ", expiresAt=" + expiresAt + "]";
    }
}
