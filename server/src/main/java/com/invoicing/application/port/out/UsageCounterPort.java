package com.invoicing.application.port.out;

import java.time.Instant;

/** Usage counters shared across servers, for rate limiting. */
public interface UsageCounterPort {

    /**
     * Atomically adds one to the key's counter in that window.
     *
     * @return the window total, including this request
     */
    int register(String key, Instant windowStart);

    /** Deletes windows that started before {@code before}. */
    void deletePrevious(Instant before);
}
