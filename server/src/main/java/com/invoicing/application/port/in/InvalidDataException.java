package com.invoicing.application.port.in;

/** An input value is not valid. The field uses the name the client sees, for example private_key. */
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
