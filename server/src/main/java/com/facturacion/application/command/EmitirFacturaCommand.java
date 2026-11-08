package com.facturacion.application.command;

import com.facturacion.domain.factura.DatosFactura;
import com.facturacion.domain.factura.FacturaInvalidaException;
import java.util.Objects;

/**
 * Pedido de emisión de una factura.
 *
 * @param idempotencyKey opcional. Repetir el pedido con la misma clave devuelve la misma factura
 *     o retoma su emisión, sin generar otro comprobante en la autoridad fiscal.
 */
public record EmitirFacturaCommand(String idempotencyKey, DatosFactura datos) {

    public EmitirFacturaCommand {
        Objects.requireNonNull(datos, "datos");
        if (idempotencyKey != null && (idempotencyKey.isBlank() || idempotencyKey.length() > 255)) {
            throw new FacturaInvalidaException("idempotencyKey", "La clave de idempotencia debe tener entre 1 y 255 caracteres");
        }
    }
}
