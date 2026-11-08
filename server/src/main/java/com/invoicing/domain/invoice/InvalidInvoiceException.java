package com.invoicing.domain.invoice;

/** The invoice data breaks a rule, before anything is sent to the tax authority. */
public class InvalidInvoiceException extends RuntimeException {

    private final String field;

    public InvalidInvoiceException(String field, String message) {
        super(message);
        this.field = field;
    }

    /** Path of the invalid field, for example receiver.documentNumber. */
    public String field() {
        return field;
    }
}
