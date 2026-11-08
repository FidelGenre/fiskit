package com.invoicing.application.port.in;

/** Un dato de entrada no es válido. El campo usa el nombre que ve el cliente, por ejemplo private_key. */
public class InvalidDataException extends RuntimeException {

    private final String field;

    public InvalidDataException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
