package com.invoicing.domain.invoice;

import java.math.BigDecimal;

/** Detalle de IVA por alícuota. La autoridad fiscal valida que el importe corresponda a la base y la tasa. */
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
