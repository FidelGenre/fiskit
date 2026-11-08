package com.facturacion.application.port.in;

/** La acción exige el email verificado. / The action requires a verified email. */
public class EmailNoVerificadoException extends RuntimeException {

    public EmailNoVerificadoException() {
        super("Verificá tu email para usar el modo live. Te mandamos un enlace al registrarte.");
    }
}
