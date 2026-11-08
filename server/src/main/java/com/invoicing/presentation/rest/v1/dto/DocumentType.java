package com.invoicing.presentation.rest.v1.dto;

import com.invoicing.domain.invoice.DocumentKind;
import com.fasterxml.jackson.annotation.JsonProperty;

public enum DocumentType {
    @JsonProperty("cuit") CUIT(DocumentKind.CUIT),
    @JsonProperty("cuil") CUIL(DocumentKind.CUIL),
    @JsonProperty("dni") DNI(DocumentKind.DNI),
    @JsonProperty("final_consumer") FINAL_CONSUMER(DocumentKind.FINAL_CONSUMER);

    private final DocumentKind toDomain;

    DocumentType(DocumentKind toDomain) {
        this.toDomain = toDomain;
    }

    public DocumentKind toDomain() {
        return toDomain;
    }
}
