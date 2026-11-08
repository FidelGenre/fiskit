package com.facturacion.domain.factura;

/** Concepto del comprobante, con su código de la autoridad fiscal. */
public enum Concepto {
    PRODUCTOS(1),
    SERVICIOS(2),
    PRODUCTOS_Y_SERVICIOS(3);

    private final int codigo;

    Concepto(int codigo) {
        this.codigo = codigo;
    }

    public int codigo() {
        return codigo;
    }

    public boolean incluyeServicios() {
        return this != PRODUCTOS;
    }
}
