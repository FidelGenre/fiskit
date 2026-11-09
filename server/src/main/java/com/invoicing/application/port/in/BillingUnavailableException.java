package com.invoicing.application.port.in;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;

/** Online payments are not configured, or the payment provider did not respond. */
public class BillingUnavailableException extends LocalizedException {

    public BillingUnavailableException(Throwable cause) {
        super(Message.of("billing.unavailable"), cause);
    }
}
