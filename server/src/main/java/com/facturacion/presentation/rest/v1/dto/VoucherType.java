package com.facturacion.presentation.rest.v1.dto;

import com.facturacion.domain.factura.TipoComprobante;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Arrays;

public enum VoucherType {
    @JsonProperty("invoice_a") INVOICE_A(TipoComprobante.FACTURA_A),
    @JsonProperty("debit_note_a") DEBIT_NOTE_A(TipoComprobante.NOTA_DEBITO_A),
    @JsonProperty("credit_note_a") CREDIT_NOTE_A(TipoComprobante.NOTA_CREDITO_A),
    @JsonProperty("invoice_b") INVOICE_B(TipoComprobante.FACTURA_B),
    @JsonProperty("debit_note_b") DEBIT_NOTE_B(TipoComprobante.NOTA_DEBITO_B),
    @JsonProperty("credit_note_b") CREDIT_NOTE_B(TipoComprobante.NOTA_CREDITO_B),
    @JsonProperty("invoice_c") INVOICE_C(TipoComprobante.FACTURA_C),
    @JsonProperty("debit_note_c") DEBIT_NOTE_C(TipoComprobante.NOTA_DEBITO_C),
    @JsonProperty("credit_note_c") CREDIT_NOTE_C(TipoComprobante.NOTA_CREDITO_C);

    private final TipoComprobante dominio;

    VoucherType(TipoComprobante dominio) {
        this.dominio = dominio;
    }

    public TipoComprobante dominio() {
        return dominio;
    }

    public static VoucherType desde(TipoComprobante tipo) {
        return Arrays.stream(values()).filter(v -> v.dominio == tipo).findFirst().orElseThrow();
    }
}
