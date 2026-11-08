package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.Environment;

/** El tenant no subió un certificado activo para el ambiente de la petición. */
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
