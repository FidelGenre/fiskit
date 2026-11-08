package com.facturacion.domain.factura;

import java.time.LocalDate;

/**
 * Comprobante al que refiere una nota de crédito o débito.
 *
 * @param cuitEmisor opcional
 * @param fecha opcional
 */
public record ComprobanteAsociado(
        TipoComprobante tipo, int puntoVenta, long numero, Long cuitEmisor, LocalDate fecha) {

    public ComprobanteAsociado {
        if (tipo == null) {
            throw new FacturaInvalidaException("comprobantesAsociados.tipo", "El tipo es obligatorio");
        }
        if (puntoVenta < 1 || puntoVenta > 99_999) {
            throw new FacturaInvalidaException("comprobantesAsociados.puntoVenta", "El punto de venta no es válido");
        }
        if (numero < 1) {
            throw new FacturaInvalidaException("comprobantesAsociados.numero", "El número no es válido");
        }
        if (cuitEmisor != null && !Cuit.esValido(cuitEmisor)) {
            throw new FacturaInvalidaException("comprobantesAsociados.cuitEmisor", "El CUIT no es válido");
        }
    }
}
