package com.facturacion.application.port.in;

/**
 * El email o la contraseña no coinciden. No dice cuál de los dos, para no revelar qué emails existen.
 *
 * <p>Email or password mismatch. It does not say which, so registered emails are not revealed.
 */
public class CredencialesInvalidasException extends RuntimeException {

    public CredencialesInvalidasException() {
        super("Email o contraseña incorrectos");
    }
}
