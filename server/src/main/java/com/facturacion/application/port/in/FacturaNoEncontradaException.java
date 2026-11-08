package com.facturacion.application.port.in;

import java.util.UUID;

public class FacturaNoEncontradaException extends RuntimeException {

    public FacturaNoEncontradaException(UUID facturaId) {
        super("No existe la factura " + facturaId);
    }
}
