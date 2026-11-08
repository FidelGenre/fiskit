package com.invoicing.application.port.in;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
/** The action requires a verified email. */
public class EmailNotVerifiedException extends LocalizedException {

    public EmailNotVerifiedException() {
        super(Message.of("email.notVerified"));
    }
}
