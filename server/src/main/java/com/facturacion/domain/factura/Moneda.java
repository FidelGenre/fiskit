package com.facturacion.domain.factura;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Moneda del comprobante, con su código de la autoridad fiscal (FEParamGetTiposMonedas) y la cotización en pesos.
 */
public record Moneda(String codigo, BigDecimal cotizacion) {

    public static final Moneda PESOS = new Moneda("PES", BigDecimal.ONE);

    public Moneda {
        if (codigo == null || !codigo.matches("[A-Z0-9]{3}")) {
            throw new FacturaInvalidaException("moneda.codigo", "El código de moneda debe tener 3 caracteres");
        }
        if (cotizacion == null || cotizacion.signum() <= 0) {
            throw new FacturaInvalidaException("moneda.cotizacion", "La cotización debe ser mayor a 0");
        }
        try {
            cotizacion = cotizacion.setScale(6, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new FacturaInvalidaException("moneda.cotizacion", "La cotización admite como máximo 6 decimales");
        }
        if (codigo.equals("PES") && cotizacion.compareTo(BigDecimal.ONE) != 0) {
            throw new FacturaInvalidaException("moneda.cotizacion", "La cotización de pesos debe ser 1");
        }
    }
}
