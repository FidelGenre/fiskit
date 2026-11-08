package com.invoicing.domain.invoice;

/** Concepto del comprobante, con su código de la autoridad fiscal. */
public enum InvoiceConcept {
    PRODUCTS(1),
    SERVICES(2),
    PRODUCTS_AND_SERVICES(3);

    private final int code;

    InvoiceConcept(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean includesServices() {
        return this != PRODUCTS;
    }
}
