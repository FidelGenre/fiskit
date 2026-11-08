package com.invoicing.application.port.in;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
/** Email or password mismatch. It does not say which, so registered emails are not revealed. */
public class InvalidCredentialsException extends LocalizedException {

    public InvalidCredentialsException() {
        super(Message.of("credentials.invalid"));
    }
}
