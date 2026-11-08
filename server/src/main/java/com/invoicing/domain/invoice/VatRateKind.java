package com.invoicing.domain.invoice;

/** Alícuotas de IVA, con su código de la autoridad fiscal (FEParamGetTiposIva). */
public enum VatRateKind {
    VAT_0(3),
    VAT_2_5(9),
    VAT_5(8),
    VAT_10_5(4),
    VAT_21(5),
    VAT_27(6);

    private final int code;

    VatRateKind(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }
}
