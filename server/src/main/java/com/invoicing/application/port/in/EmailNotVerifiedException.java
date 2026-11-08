package com.invoicing.application.port.in;

/** La acción exige el email verificado. / The action requires a verified email. */
public class EmailNotVerifiedException extends RuntimeException {

    public EmailNotVerifiedException() {
        super("Verificá tu email para usar el modo live. Te mandamos un enlace al registrarte.");
    }
}
