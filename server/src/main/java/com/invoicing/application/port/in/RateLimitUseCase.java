package com.invoicing.application.port.in;

import com.invoicing.application.command.TenantContext;
import java.time.Duration;

/** Rate limits. Each call counts one request and says whether it fits within the limit. */
public interface RateLimitUseCase {

    /** Public API: per company and environment. */
    Usage api(TenantContext context);

    /** Login attempts per IP. */
    Usage login(String ip);

    /** Company sign-ups per IP. */
    Usage signup(String ip);

    /** Password-reset and verification requests per IP (emails and links). */
    Usage recovery(String ip);

    /** Contact form messages per IP; same limit as sign-ups. */
    Usage contact(String ip);

    /** Deletes old counters; called by a scheduled task. */
    void clean();

    /**
     * @param remaining requests left in the window (0 if exceeded)
     * @param reset time until the next window starts
     */
    record Usage(boolean allowed, int limit, int remaining, Duration restart) {

        /** @throws RateLimitExceededException if the request does not fit within the limit */
        public void require() {
            if (!allowed) {
                throw new RateLimitExceededException(restart);
            }
        }
    }
}
