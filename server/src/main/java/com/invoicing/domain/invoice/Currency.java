package com.invoicing.domain.invoice;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Moneda del comprobante, con su código de la autoridad fiscal (FEParamGetTiposMonedas) y la cotización en pesos.
 */
public record Currency(String code, BigDecimal exchangeRate) {

    public static final Currency PESOS = new Currency("PES", BigDecimal.ONE);

    public Currency {
        if (code == null || !code.matches("[A-Z0-9]{3}")) {
            throw new InvalidInvoiceException("currency.code", "El código de moneda debe tener 3 caracteres");
        }
        if (exchangeRate == null || exchangeRate.signum() <= 0) {
            throw new InvalidInvoiceException("currency.exchangeRate", "La cotización debe ser mayor a 0");
        }
        try {
            exchangeRate = exchangeRate.setScale(6, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new InvalidInvoiceException("currency.exchangeRate", "La cotización admite como máximo 6 decimales");
        }
        if (code.equals("PES") && exchangeRate.compareTo(BigDecimal.ONE) != 0) {
            throw new InvalidInvoiceException("currency.exchangeRate", "La cotización de pesos debe ser 1");
        }
    }
}
