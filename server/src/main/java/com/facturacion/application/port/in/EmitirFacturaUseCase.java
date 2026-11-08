package com.facturacion.application.port.in;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.command.EmitirFacturaCommand;

public interface EmitirFacturaUseCase {

    /**
     * Emite la factura en la autoridad fiscal y persiste el resultado.
     *
     * <p>Un rechazo de la autoridad fiscal es un resultado, no una excepción: vuelve con estado REJECTED y los
     * errores de la autoridad fiscal. Si no se sabe si la autoridad fiscal la autorizó, vuelve con estado RECONCILING; repetir
     * el pedido con la misma clave de idempotencia lo resuelve.
     *
     * @throws com.facturacion.domain.factura.FacturaInvalidaException si los datos no son válidos
     * @throws com.facturacion.application.port.out.IdempotenciaConflictoException si la clave ya se usó con otros datos
     * @throws com.facturacion.application.port.out.AutenticacionAutoridadException si no se obtuvo un ticket de WSAA
     * @throws com.facturacion.application.port.out.FacturacionAutoridadException si la autoridad fiscal falló antes de recibir la
     *     factura; no se emitió nada y se puede reintentar con la misma clave
     */
    ResultadoEmision emitir(ContextoTenant contexto, EmitirFacturaCommand comando);
}
