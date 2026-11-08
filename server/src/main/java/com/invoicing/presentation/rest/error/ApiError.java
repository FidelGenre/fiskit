package com.invoicing.presentation.rest.error;

import com.invoicing.presentation.rest.v1.dto.InvoiceResponse;
import com.invoicing.presentation.rest.v1.dto.InvoiceResponse.AuthorityMessage;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * Single API error format, inside {"error": {...}}.
 *
 * @param type stable category: invalid_request_error, authentication_error, idempotency_error,
 *     authority_error or api_error
 * @param code stable, machine-readable reason, for example parameter_invalid
 * @param param request field that caused the error, in JSON notation
 * @param authorityErrors errors exactly as reported by the tax authority
 * @param invoice the invoice, when the error refers to one that was recorded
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
