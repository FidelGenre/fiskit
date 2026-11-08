package com.invoicing.application.port.in;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
/** An input value is not valid. The field uses the name the client sees, for example private_key. */
public class InvalidDataException extends LocalizedException {

    private final String field;

    public InvalidDataException(String field, Message message) {
        super(message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
