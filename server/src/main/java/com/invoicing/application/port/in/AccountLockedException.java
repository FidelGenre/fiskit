package com.invoicing.application.port.in;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
import java.time.Duration;

/** Too many consecutive failed attempts: the account is locked for a while. */
public class AccountLockedException extends LocalizedException {

    private final Duration remaining;

    public AccountLockedException(Duration remaining) {
        super(Message.of("account.locked", Math.max(1, remaining.toMinutes())));
        this.remaining = remaining;
    }

    public Duration remaining() {
        return remaining;
    }
}
