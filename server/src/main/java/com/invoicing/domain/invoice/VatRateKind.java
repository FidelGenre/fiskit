package com.invoicing.domain.invoice;

import java.math.BigDecimal;

/** VAT rates, with their tax authority code (FEParamGetTiposIva). */
public enum VatRateKind {
    VAT_0(3, "0"),
    VAT_2_5(9, "2.5"),
    VAT_5(8, "5"),
    VAT_10_5(4, "10.5"),
    VAT_21(5, "21"),
    VAT_27(6, "27");

    private final int code;
    private final BigDecimal percentage;

    VatRateKind(int code, String percentage) {
        this.code = code;
        this.percentage = new BigDecimal(percentage);
    }

    /** For example 21 for 21 %. */
    public BigDecimal percentage() {
        return percentage;
    }

    public int code() {
        return code;
    }
}
