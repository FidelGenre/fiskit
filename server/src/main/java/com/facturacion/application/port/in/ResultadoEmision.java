package com.facturacion.application.port.in;

import com.facturacion.domain.factura.EstadoFactura;
import com.facturacion.domain.factura.Factura;
import com.facturacion.domain.factura.MensajeAutoridad;
import com.facturacion.domain.factura.TipoComprobante;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Resultado de emitir una factura.
 *
 * @param numero número de comprobante; solo informado si fue autorizada
 * @param cae solo informado si fue autorizada
 * @param caeVencimiento solo informado si fue autorizada
 * @param errores motivos del rechazo de la autoridad fiscal
 */
public record ResultadoEmision(
        UUID facturaId,
        EstadoFactura estado,
        int puntoVenta,
        TipoComprobante tipo,
        Long numero,
        String cae,
        LocalDate caeVencimiento,
        List<MensajeAutoridad> observaciones,
        List<MensajeAutoridad> errores) {

    public static ResultadoEmision desde(Factura factura) {
        boolean autorizada = factura.estado() == EstadoFactura.AUTHORIZED;
        return new ResultadoEmision(
                factura.id(),
                factura.estado(),
                factura.puntoVenta(),
                factura.tipo(),
                autorizada ? factura.numero() : null,
                factura.cae(),
                factura.caeVencimiento(),
                factura.observaciones(),
                factura.errores());
    }
}
