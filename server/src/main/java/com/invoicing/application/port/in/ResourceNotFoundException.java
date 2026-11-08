package com.invoicing.application.port.in;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
public class ResourceNotFoundException extends LocalizedException {

    public ResourceNotFoundException(Message message) {
        super(message);
    }
}
