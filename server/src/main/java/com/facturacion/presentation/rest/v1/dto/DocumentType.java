package com.facturacion.presentation.rest.v1.dto;

import com.facturacion.domain.factura.TipoDocumento;
import com.fasterxml.jackson.annotation.JsonProperty;

public enum DocumentType {
    @JsonProperty("cuit") CUIT(TipoDocumento.CUIT),
    @JsonProperty("cuil") CUIL(TipoDocumento.CUIL),
    @JsonProperty("dni") DNI(TipoDocumento.DNI),
    @JsonProperty("final_consumer") FINAL_CONSUMER(TipoDocumento.CONSUMIDOR_FINAL);

    private final TipoDocumento dominio;

    DocumentType(TipoDocumento dominio) {
        this.dominio = dominio;
    }

    public TipoDocumento dominio() {
        return dominio;
    }
}
