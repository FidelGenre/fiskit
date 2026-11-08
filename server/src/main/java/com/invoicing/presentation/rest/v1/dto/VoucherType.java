package com.invoicing.presentation.rest.v1.dto;

import com.invoicing.domain.invoice.VoucherKind;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Arrays;

public enum VoucherType {
    @JsonProperty("invoice_a") INVOICE_A(VoucherKind.INVOICE_A),
    @JsonProperty("debit_note_a") DEBIT_NOTE_A(VoucherKind.DEBIT_NOTE_A),
    @JsonProperty("credit_note_a") CREDIT_NOTE_A(VoucherKind.CREDIT_NOTE_A),
    @JsonProperty("invoice_b") INVOICE_B(VoucherKind.INVOICE_B),
    @JsonProperty("debit_note_b") DEBIT_NOTE_B(VoucherKind.DEBIT_NOTE_B),
    @JsonProperty("credit_note_b") CREDIT_NOTE_B(VoucherKind.CREDIT_NOTE_B),
    @JsonProperty("invoice_c") INVOICE_C(VoucherKind.INVOICE_C),
    @JsonProperty("debit_note_c") DEBIT_NOTE_C(VoucherKind.DEBIT_NOTE_C),
    @JsonProperty("credit_note_c") CREDIT_NOTE_C(VoucherKind.CREDIT_NOTE_C);

    private final VoucherKind toDomain;

    VoucherType(VoucherKind toDomain) {
        this.toDomain = toDomain;
    }

    public VoucherKind toDomain() {
        return toDomain;
    }

    public static VoucherType from(VoucherKind type) {
        return Arrays.stream(values()).filter(v -> v.toDomain == type).findFirst().orElseThrow();
    }
}
