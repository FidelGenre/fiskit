package com.invoicing.domain.invoice;

import java.util.Arrays;

/** Supported voucher types, with their tax authority code (FEParamGetTiposCbte). */
public enum VoucherKind {
    INVOICE_A(1, 'A'),
    DEBIT_NOTE_A(2, 'A'),
    CREDIT_NOTE_A(3, 'A'),
    INVOICE_B(6, 'B'),
    DEBIT_NOTE_B(7, 'B'),
    CREDIT_NOTE_B(8, 'B'),
    INVOICE_C(11, 'C'),
    DEBIT_NOTE_C(12, 'C'),
    CREDIT_NOTE_C(13, 'C');

    private final int code;
    private final char letter;

    VoucherKind(int code, char letter) {
        this.code = code;
        this.letter = letter;
    }

    public int code() {
        return code;
    }

    /** Type A vouchers go to a VAT-registered company: the receiver must be identified. */
    public boolean requiresIdentifiedReceiver() {
        return letter == 'A';
    }

    /** Type C vouchers do not itemize VAT. */
    public boolean itemizesVat() {
        return letter != 'C';
    }

    public static VoucherKind fromCode(int code) {
        return Arrays.stream(values())
                .filter(type -> type.code == code)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown voucher type: " + code));
    }
}
