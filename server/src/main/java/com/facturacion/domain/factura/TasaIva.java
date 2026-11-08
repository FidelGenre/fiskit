package com.facturacion.domain.factura;

/** Alícuotas de IVA, con su código de la autoridad fiscal (FEParamGetTiposIva). */
public enum TasaIva {
    IVA_0(3),
    IVA_2_5(9),
    IVA_5(8),
    IVA_10_5(4),
    IVA_21(5),
    IVA_27(6);

    private final int codigo;

    TasaIva(int codigo) {
        this.codigo = codigo;
    }

    public int codigo() {
        return codigo;
    }
}
