package com.facturacion.domain.factura;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Estado persistido de una factura.
 *
 * @param numero asignado mientras se procesa o al autorizarse; null en otro caso
 */
public record Factura(
        UUID id,
        EstadoFactura estado,
        int puntoVenta,
        TipoComprobante tipo,
        Long numero,
        String cae,
        LocalDate caeVencimiento,
        List<MensajeAutoridad> observaciones,
        List<MensajeAutoridad> errores) {

    public Factura {
        observaciones = observaciones == null ? List.of() : List.copyOf(observaciones);
        errores = errores == null ? List.of() : List.copyOf(errores);
    }
}
