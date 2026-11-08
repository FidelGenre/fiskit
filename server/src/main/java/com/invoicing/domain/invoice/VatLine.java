package com.invoicing.domain.invoice;

import com.invoicing.domain.message.Message;
import java.math.BigDecimal;

/** VAT detail per rate. The tax authority checks that the amount matches the base and the rate. */
public record VatLine(VatRateKind rate, BigDecimal taxableBase, BigDecimal amount) {

    public VatLine {
        if (rate == null) {
            throw new InvalidInvoiceException("vatBreakdown.rate", Message.of("vat.rate.required"));
        }
        if (taxableBase == null || amount == null) {
            throw new InvalidInvoiceException("vatBreakdown", Message.of("vat.baseAndAmount.required"));
        }
        taxableBase = Amounts.money("vatBreakdown.taxableBase", taxableBase);
        amount = Amounts.money("vatBreakdown.amount", amount);
    }
}
