package com.facturacion.application.port.in;

import com.facturacion.application.command.ContextoTenant;
import java.util.UUID;

public interface ConsultarFacturaUseCase {

    /**
     * Estado actual de una factura del tenant en el ambiente de la petición. Solo lee: una factura
     * en RECONCILING se resuelve repitiendo el POST con la misma clave de idempotencia.
     *
     * @throws FacturaNoEncontradaException si no existe para ese tenant y ambiente
     */
    ResultadoEmision obtener(ContextoTenant contexto, UUID facturaId);
}
