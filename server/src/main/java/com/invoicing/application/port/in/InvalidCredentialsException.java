package com.invoicing.application.port.in;

/** Email or password mismatch. It does not say which, so registered emails are not revealed. */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Email o contraseña incorrectos");
    }
}
