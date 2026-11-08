package com.invoicing.application.port.in;

import com.invoicing.application.command.TenantContext;
import java.util.UUID;

public interface GetInvoiceUseCase {

    /**
     * Estado actual de una factura del tenant en el ambiente de la petición. Solo lee: una factura
     * en RECONCILING se resuelve repitiendo el POST con la misma clave de idempotencia.
     *
     * @throws FacturaNoEncontradaException si no existe para ese tenant y ambiente
     */
    IssueResult get(TenantContext context, UUID invoiceId);
}
