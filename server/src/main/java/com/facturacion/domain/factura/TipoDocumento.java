package com.facturacion.domain.factura;

/** Tipo de documento del receptor, con su código de la autoridad fiscal (FEParamGetTiposDoc). */
public enum TipoDocumento {
    CUIT(80),
    CUIL(86),
    DNI(96),
    CONSUMIDOR_FINAL(99);

    private final int codigo;

    TipoDocumento(int codigo) {
        this.codigo = codigo;
    }

    public int codigo() {
        return codigo;
    }
}
