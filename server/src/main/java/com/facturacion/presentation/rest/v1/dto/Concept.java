package com.facturacion.presentation.rest.v1.dto;

import com.facturacion.domain.factura.Concepto;
import com.fasterxml.jackson.annotation.JsonProperty;

public enum Concept {
    @JsonProperty("products") PRODUCTS(Concepto.PRODUCTOS),
    @JsonProperty("services") SERVICES(Concepto.SERVICIOS),
    @JsonProperty("products_and_services") PRODUCTS_AND_SERVICES(Concepto.PRODUCTOS_Y_SERVICIOS);

    private final Concepto dominio;

    Concept(Concepto dominio) {
        this.dominio = dominio;
    }

    public Concepto dominio() {
        return dominio;
    }
}
