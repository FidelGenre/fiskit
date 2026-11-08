package com.invoicing.application.command;

import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.InvalidInvoiceException;
import java.util.Objects;

/**
 * Pedido de emisión de una factura.
 *
 * @param idempotencyKey opcional. Repetir el pedido con la misma clave devuelve la misma factura
 *     o retoma su emisión, sin generar otro comprobante en la autoridad fiscal.
 */
public record IssueInvoiceCommand(String idempotencyKey, InvoiceData data) {

    public IssueInvoiceCommand {
        Objects.requireNonNull(data, "data");
        if (idempotencyKey != null && (idempotencyKey.isBlank() || idempotencyKey.length() > 255)) {
            throw new InvalidInvoiceException("idempotencyKey", "La clave de idempotencia debe tener entre 1 y 255 caracteres");
        }
    }
}
