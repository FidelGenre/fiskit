package com.facturacion.domain.factura;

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
public record Importes(
        BigDecimal total,
        BigDecimal noGravado,
        BigDecimal neto,
        BigDecimal exento,
        BigDecimal tributos,
        BigDecimal iva) {

    public Importes {
        if (total == null) {
            throw new FacturaInvalidaException("importes.total", "El importe total es obligatorio");
        }
        total = dinero("importes.total", total);
        noGravado = dinero("importes.noGravado", noGravado);
        neto = dinero("importes.neto", neto);
        exento = dinero("importes.exento", exento);
        tributos = dinero("importes.tributos", tributos);
        iva = dinero("importes.iva", iva);

        BigDecimal suma = noGravado.add(neto).add(exento).add(tributos).add(iva);
        if (suma.compareTo(total) != 0) {
            throw new FacturaInvalidaException("importes.total",
                    "El total (" + total + ") debe ser la suma de no gravado, neto, exento, tributos e IVA (" + suma + ")");
        }
    }

    static BigDecimal dinero(String campo, BigDecimal valor) {
        if (valor == null) {
            return BigDecimal.ZERO.setScale(2);
        }
        if (valor.signum() < 0) {
            throw new FacturaInvalidaException(campo, "El importe no puede ser negativo");
        }
        try {
            return valor.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new FacturaInvalidaException(campo, "El importe admite como máximo 2 decimales");
        }
    }
}
