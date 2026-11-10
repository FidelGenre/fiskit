package com.invoicing.application.usecase;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * When to issue again an invoice that could not reach the tax authority: often at first, then spaced,
 * for up to a day. Past that, the invoice fails and the company is notified.
 */
final class RetrySchedule {

    private static final List<Duration> DELAYS = List.of(
            Duration.ofMinutes(1), Duration.ofMinutes(2), Duration.ofMinutes(5), Duration.ofMinutes(10),
            Duration.ofMinutes(15), Duration.ofMinutes(30), Duration.ofHours(1), Duration.ofHours(2),
            Duration.ofHours(4));
    static final Duration GIVE_UP_AFTER = Duration.ofHours(24);

    private RetrySchedule() {
    }

    /** @param attempts background attempts already made */
    static Duration delay(int attempts) {
        return DELAYS.get(Math.min(Math.max(attempts, 0), DELAYS.size() - 1));
    }

    /** True if the invoice, created at {@code createdAt}, should not be retried after {@code now}. */
    static boolean exhausted(Instant createdAt, Instant now) {
        return !now.isBefore(createdAt.plus(GIVE_UP_AFTER));
    }
}
