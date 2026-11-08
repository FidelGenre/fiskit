package com.invoicing.application.port.in;

/**
 * El enlace del email no existe, ya se usó o venció. / The email link does not exist, was used or
 * expired.
 */
public class InvalidTokenException extends RuntimeException {

    public InvalidTokenException() {
        super("El enlace no es válido o venció. Pedí uno nuevo.");
    }
}
