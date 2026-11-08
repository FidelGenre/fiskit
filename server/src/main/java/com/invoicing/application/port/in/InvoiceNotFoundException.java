package com.invoicing.application.port.in;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
import java.util.UUID;

public class InvoiceNotFoundException extends LocalizedException {

    public InvoiceNotFoundException(UUID invoiceId) {
        super(Message.of("invoice.notFound", invoiceId));
    }
}
