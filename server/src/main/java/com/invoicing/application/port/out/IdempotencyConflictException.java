package com.invoicing.application.port.out;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
/** The idempotency key was already used with other data. */
public class IdempotencyConflictException extends LocalizedException {

    public IdempotencyConflictException(String idempotencyKey) {
        super(Message.of("idempotency.conflict", idempotencyKey));
    }
}
