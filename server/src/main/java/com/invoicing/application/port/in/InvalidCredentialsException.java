package com.invoicing.application.port.in;

/**
 * El email o la contraseña no coinciden. No dice cuál de los dos, para no revelar qué emails existen.
 *
 * <p>Email or password mismatch. It does not say which, so registered emails are not revealed.
 */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Email o contraseña incorrectos");
    }
}
