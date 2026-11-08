package com.invoicing.domain.invoice;

import java.math.BigDecimal;

/** VAT detail per rate. The tax authority checks that the amount matches the base and the rate. */
public record VatLine(VatRateKind rate, BigDecimal taxableBase, BigDecimal amount) {

    public VatLine {
        if (rate == null) {
            throw new InvalidInvoiceException("vatBreakdown.rate", "La tasa de IVA es obligatoria");
        }
        if (taxableBase == null || amount == null) {
            throw new InvalidInvoiceException("vatBreakdown", "La base imponible y el importe son obligatorios");
        }
        taxableBase = Amounts.money("vatBreakdown.taxableBase", taxableBase);
        amount = Amounts.money("vatBreakdown.amount", amount);
    }
}
