package com.facturacion.presentation.rest.v1.dto;

import com.facturacion.domain.factura.TasaIva;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Porcentaje de IVA como texto, para no depender de la representación de decimales de cada cliente. */
public enum VatRate {
    @JsonProperty("0") VAT_0(TasaIva.IVA_0),
    @JsonProperty("2.5") VAT_2_5(TasaIva.IVA_2_5),
    @JsonProperty("5") VAT_5(TasaIva.IVA_5),
    @JsonProperty("10.5") VAT_10_5(TasaIva.IVA_10_5),
    @JsonProperty("21") VAT_21(TasaIva.IVA_21),
    @JsonProperty("27") VAT_27(TasaIva.IVA_27);

    private final TasaIva dominio;

    VatRate(TasaIva dominio) {
        this.dominio = dominio;
    }

    public TasaIva dominio() {
        return dominio;
    }
}
