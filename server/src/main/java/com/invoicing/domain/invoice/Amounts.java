package com.invoicing.domain.invoice;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Importes del comprobante en la moneda de la factura, con 2 decimales. Los importes parciales
 * en null se toman como 0.
 *
 * @param noGravado ImpTotConc
 * @param neto ImpNeto, gravado
 * @param exento ImpOpEx
 * @param tributos ImpTrib
 * @param iva ImpIVA
 */
public record Amounts(
        BigDecimal total,
        BigDecimal untaxed,
        BigDecimal net,
        BigDecimal exempt,
        BigDecimal otherTaxes,
        BigDecimal vat) {

    public Amounts {
        if (total == null) {
            throw new InvalidInvoiceException("amounts.total", "El importe total es obligatorio");
        }
        total = money("amounts.total", total);
        untaxed = money("amounts.untaxed", untaxed);
        net = money("amounts.net", net);
        exempt = money("amounts.exempt", exempt);
        otherTaxes = money("amounts.otherTaxes", otherTaxes);
        vat = money("amounts.vat", vat);

        BigDecimal sum = untaxed.add(net).add(exempt).add(otherTaxes).add(vat);
        if (sum.compareTo(total) != 0) {
            throw new InvalidInvoiceException("amounts.total",
                    "El total (" + total + ") debe ser la suma de no gravado, neto, exento, tributos e IVA (" + sum + ")");
        }
    }

    static BigDecimal money(String field, BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2);
        }
        if (value.signum() < 0) {
            throw new InvalidInvoiceException(field, "El importe no puede ser negativo");
        }
        try {
            return value.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new InvalidInvoiceException(field, "El importe admite como máximo 2 decimales");
        }
    }
}
