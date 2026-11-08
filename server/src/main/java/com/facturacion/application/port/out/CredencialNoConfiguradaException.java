package com.facturacion.application.port.out;

import com.facturacion.domain.certificado.Ambiente;

/** El tenant no subió un certificado activo para el ambiente de la petición. */
public class CredencialNoConfiguradaException extends RuntimeException {

    private final Ambiente ambiente;

    public CredencialNoConfiguradaException(Ambiente ambiente) {
        super("No hay un certificado de la autoridad fiscal activo para " + (ambiente == Ambiente.LIVE ? "producción" : "homologación")
                + ". Subilo desde el dashboard.");
        this.ambiente = ambiente;
    }

    public Ambiente ambiente() {
        return ambiente;
    }
}
