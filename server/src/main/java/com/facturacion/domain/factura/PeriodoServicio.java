package com.facturacion.domain.factura;

import java.time.LocalDate;

/** Fechas obligatorias cuando el concepto incluye servicios. */
public record PeriodoServicio(LocalDate desde, LocalDate hasta, LocalDate vencimientoPago) {

    public PeriodoServicio {
        if (desde == null || hasta == null || vencimientoPago == null) {
            throw new FacturaInvalidaException("periodoServicio",
                    "Desde, hasta y vencimiento de pago son obligatorios para servicios");
        }
        if (hasta.isBefore(desde)) {
            throw new FacturaInvalidaException("periodoServicio.hasta", "El período termina antes de empezar");
        }
    }
}
