package com.invoicing.domain.invoice;

/** Tipo de documento del receptor, con su código de la autoridad fiscal (FEParamGetTiposDoc). */
public enum DocumentKind {
    CUIT(80),
    CUIL(86),
    DNI(96),
    FINAL_CONSUMER(99);

    private final int code;

    DocumentKind(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }
}
