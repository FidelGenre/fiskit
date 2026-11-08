package com.facturacion.domain.factura;

/** Los datos de la factura no cumplen una regla, antes de enviar nada a la autoridad fiscal. */
public class FacturaInvalidaException extends RuntimeException {

    private final String campo;

    public FacturaInvalidaException(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    /** Ruta del campo inválido, por ejemplo receptor.numeroDocumento. */
    public String campo() {
        return campo;
    }
}
