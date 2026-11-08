package com.invoicing.presentation.rest.v1.dto;

import com.invoicing.domain.invoice.InvoiceConcept;
import com.fasterxml.jackson.annotation.JsonProperty;

public enum Concept {
    @JsonProperty("products") PRODUCTS(InvoiceConcept.PRODUCTS),
    @JsonProperty("services") SERVICES(InvoiceConcept.SERVICES),
    @JsonProperty("products_and_services") PRODUCTS_AND_SERVICES(InvoiceConcept.PRODUCTS_AND_SERVICES);

    private final InvoiceConcept toDomain;

    Concept(InvoiceConcept toDomain) {
        this.toDomain = toDomain;
    }

    public InvoiceConcept toDomain() {
        return toDomain;
    }
}
