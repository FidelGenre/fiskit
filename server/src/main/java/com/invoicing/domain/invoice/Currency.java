package com.invoicing.domain.invoice;

import com.invoicing.domain.message.Message;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Voucher currency, with its tax authority code (FEParamGetTiposMonedas) and the exchange rate in pesos. */
public record Currency(String code, BigDecimal exchangeRate) {

    public static final Currency PESOS = new Currency("PES", BigDecimal.ONE);

    public Currency {
        if (code == null || !code.matches("[A-Z0-9]{3}")) {
            throw new InvalidInvoiceException("currency.code", Message.of("invoice.currency.code"));
        }
        if (exchangeRate == null || exchangeRate.signum() <= 0) {
            throw new InvalidInvoiceException("currency.exchangeRate", Message.of("invoice.currency.rate.positive"));
        }
        try {
            exchangeRate = exchangeRate.setScale(6, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new InvalidInvoiceException("currency.exchangeRate", Message.of("invoice.currency.rate.decimals"));
        }
        if (code.equals("PES") && exchangeRate.compareTo(BigDecimal.ONE) != 0) {
            throw new InvalidInvoiceException("currency.exchangeRate", Message.of("invoice.currency.rate.pesos"));
        }
    }
}
