package com.invoicing.application.port.in;

import java.time.Duration;

/**
 * Se superó un límite de uso. / A rate limit was exceeded.
 */
public class RateLimitExceededException extends RuntimeException {

    private final Duration retryAfter;

    public RateLimitExceededException(Duration retryAfter) {
        super("Demasiados pedidos. Probá de nuevo en " + readableSeconds(retryAfter) + ".");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }

    private static String readableSeconds(Duration duration) {
        long seconds = Math.max(1, duration.toSeconds());
        return seconds < 120 ? seconds + " segundos" : Math.ceilDiv(seconds, 60) + " minutos";
    }
}
