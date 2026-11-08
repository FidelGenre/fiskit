package com.facturacion.presentation.rest.error;

import com.facturacion.presentation.rest.v1.dto.InvoiceResponse;
import com.facturacion.presentation.rest.v1.dto.InvoiceResponse.AuthorityMessage;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * Formato único de error de la API, dentro de {"error": {...}}.
 *
 * @param type categoría estable: invalid_request_error, authentication_error, idempotency_error,
 *     authority_error o api_error
 * @param code motivo estable y legible por máquina, por ejemplo parameter_invalid
 * @param param campo del pedido que causó el error, en la notación del JSON
 * @param authorityErrors errores tal como los informó la autoridad fiscal
 * @param invoice la factura, cuando el error se refiere a una que quedó registrada
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonNaming(SnakeCaseStrategy.class)
public record ApiError(
        String type,
        String code,
        String message,
        String param,
        String requestId,
        List<AuthorityMessage> authorityErrors,
        InvoiceResponse invoice) {

    public record Envelope(ApiError error) {
    }
}
