package com.invoicing.domain.invoice;

/** Receiver document type, with its tax authority code (FEParamGetTiposDoc). */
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
