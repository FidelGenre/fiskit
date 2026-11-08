package com.invoicing.application.port.in;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
import java.time.Duration;

/** A rate limit was exceeded. */
public class RateLimitExceededException extends LocalizedException {

    private final Duration retryAfter;

    public RateLimitExceededException(Duration retryAfter) {
        super(Message.of("rateLimit.exceeded", readableSeconds(retryAfter)));
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }

    private static Message readableSeconds(Duration duration) {
        long seconds = Math.max(1, duration.toSeconds());
        return seconds < 120 ? Message.of("duration.seconds", seconds) : Message.of("duration.minutes", Math.ceilDiv(seconds, 60));
    }
}
