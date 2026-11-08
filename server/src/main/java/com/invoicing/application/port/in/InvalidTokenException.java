package com.invoicing.application.port.in;

/** The email link does not exist, was already used or expired. */
public class InvalidTokenException extends RuntimeException {

    public InvalidTokenException() {
        super("El enlace no es válido o venció. Pedí uno nuevo.");
    }
}
