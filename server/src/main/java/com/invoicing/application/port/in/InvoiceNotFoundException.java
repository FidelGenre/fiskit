package com.invoicing.application.port.in;

import java.util.UUID;

public class InvoiceNotFoundException extends RuntimeException {

    public InvoiceNotFoundException(UUID invoiceId) {
        super("No existe la factura " + invoiceId);
    }
}
