package com.invoicing.domain.invoice;

/** Los datos de la factura no cumplen una regla, antes de enviar nada a la autoridad fiscal. */
public class InvalidInvoiceException extends RuntimeException {

    private final String field;

    public InvalidInvoiceException(String field, String message) {
        super(message);
        this.field = field;
    }

    /** Ruta del campo inválido, por ejemplo receptor.numeroDocumento. */
    public String field() {
        return field;
    }
}
