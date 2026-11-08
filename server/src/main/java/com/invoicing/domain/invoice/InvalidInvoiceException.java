package com.invoicing.domain.invoice;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
/** The invoice data breaks a rule, before anything is sent to the tax authority. */
public class InvalidInvoiceException extends LocalizedException {

    private final String field;

    public InvalidInvoiceException(String field, Message message) {
        super(message);
        this.field = field;
    }

    /** Path of the invalid field, for example receiver.documentNumber. */
    public String field() {
        return field;
    }
}
