package com.facturacion.presentation.rest.v1.dto;

import java.time.LocalDate;
import java.util.List;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * Factura tal como la expone la API.
 *
 * @param status pending, processing, authorized, rejected, reconciling o failed
 * @param number, cae y caeDueDate solo vienen informados en una factura autorizada
 */
@JsonNaming(SnakeCaseStrategy.class)
public record InvoiceResponse(
        String id,
        String object,
        String status,
        int pointOfSale,
        VoucherType voucherType,
        Long number,
        String cae,
        LocalDate caeDueDate,
        List<AuthorityMessage> authorityObservations,
        List<AuthorityMessage> authorityErrors) {

    @JsonNaming(SnakeCaseStrategy.class)
    public record AuthorityMessage(int code, String message) {
    }
}
