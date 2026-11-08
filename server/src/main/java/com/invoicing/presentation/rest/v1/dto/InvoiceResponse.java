package com.invoicing.presentation.rest.v1.dto;

import java.time.LocalDate;
import java.util.List;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * Invoice as exposed by the API.
 *
 * @param status pending, processing, authorized, rejected, reconciling or failed
 * @param number, cae and caeDueDate are only set on an authorized invoice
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
