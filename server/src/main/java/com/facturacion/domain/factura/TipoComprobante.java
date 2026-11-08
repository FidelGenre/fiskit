package com.facturacion.domain.factura;

import java.util.Arrays;

/** Tipos de comprobante soportados, con su código de la autoridad fiscal (FEParamGetTiposCbte). */
public enum TipoComprobante {
    FACTURA_A(1, 'A'),
    NOTA_DEBITO_A(2, 'A'),
    NOTA_CREDITO_A(3, 'A'),
    FACTURA_B(6, 'B'),
    NOTA_DEBITO_B(7, 'B'),
    NOTA_CREDITO_B(8, 'B'),
    FACTURA_C(11, 'C'),
    NOTA_DEBITO_C(12, 'C'),
    NOTA_CREDITO_C(13, 'C');

    private final int codigo;
    private final char clase;

    TipoComprobante(int codigo, char clase) {
        this.codigo = codigo;
        this.clase = clase;
    }

    public int codigo() {
        return codigo;
    }

    /** Los comprobantes C no discriminan IVA. */
    public boolean discriminaIva() {
        return clase != 'C';
    }

    public static TipoComprobante desdeCodigo(int codigo) {
        return Arrays.stream(values())
                .filter(tipo -> tipo.codigo == codigo)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Tipo de comprobante desconocido: " + codigo));
    }
}
