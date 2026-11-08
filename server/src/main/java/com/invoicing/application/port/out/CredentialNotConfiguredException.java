package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.Environment;

/** The tenant has not uploaded an active certificate for the request's environment. */
public class CredentialNotConfiguredException extends RuntimeException {

    private final Environment environment;

    public CredentialNotConfiguredException(Environment environment) {
        super("No hay un certificado de la autoridad fiscal activo para " + (environment == Environment.LIVE ? "producción" : "homologación")
                + ". Subilo desde el dashboard.");
        this.environment = environment;
    }

    public Environment environment() {
        return environment;
    }
}
