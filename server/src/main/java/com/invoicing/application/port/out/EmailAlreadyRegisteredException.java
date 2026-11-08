package com.invoicing.application.port.out;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
/** A user with that email already exists. */
public class EmailAlreadyRegisteredException extends LocalizedException {

    public EmailAlreadyRegisteredException() {
        super(Message.of("email.taken"));
    }
}
