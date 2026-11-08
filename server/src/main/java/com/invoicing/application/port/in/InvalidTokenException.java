package com.invoicing.application.port.in;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
/** The email link does not exist, was already used or expired. */
public class InvalidTokenException extends LocalizedException {

    public InvalidTokenException() {
        super(Message.of("token.invalid"));
    }
}
