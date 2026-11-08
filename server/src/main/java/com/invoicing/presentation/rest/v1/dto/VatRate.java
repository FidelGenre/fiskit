package com.invoicing.presentation.rest.v1.dto;

import com.invoicing.domain.invoice.VatRateKind;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Porcentaje de IVA como texto, para no depender de la representación de decimales de cada cliente. */
public enum VatRate {
    @JsonProperty("0") VAT_0(VatRateKind.VAT_0),
    @JsonProperty("2.5") VAT_2_5(VatRateKind.VAT_2_5),
    @JsonProperty("5") VAT_5(VatRateKind.VAT_5),
    @JsonProperty("10.5") VAT_10_5(VatRateKind.VAT_10_5),
    @JsonProperty("21") VAT_21(VatRateKind.VAT_21),
    @JsonProperty("27") VAT_27(VatRateKind.VAT_27);

    private final VatRateKind toDomain;

    VatRate(VatRateKind toDomain) {
        this.toDomain = toDomain;
    }

    public VatRateKind toDomain() {
        return toDomain;
    }
}
