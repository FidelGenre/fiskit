package com.invoicing.presentation.rest.v1.dto;

import io.swagger.v3.oas.annotations.media.Schema;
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
        @Schema(description = "Invoice id in FisKit, to query it later.", example = "6f1c2a90-3b7d-4c1e-9a52-0d8e7f6b1c23")
        String id,
        @Schema(description = "Always invoice.", example = "invoice")
        String object,
        @Schema(description = "authorized (final, with CAE), rejected (final), pending, processing or reconciling (in progress: query it again) or failed.", example = "authorized")
        String status,
        @Schema(description = "Point of sale used.", example = "1")
        int pointOfSale,
        VoucherType voucherType,
        @Schema(description = "Number assigned by ARCA. Only when authorized.", example = "1842")
        Long number,
        @Schema(description = "Electronic authorization code (CAE). Only when authorized.", example = "76451234567890")
        String cae,
        @Schema(description = "Date until which the CAE is valid.", example = "2026-11-20")
        LocalDate caeDueDate,
        @Schema(description = "Warnings from ARCA on an authorized voucher.")
        List<AuthorityMessage> authorityObservations,
        @Schema(description = "ARCA's reasons when it rejected the voucher.")
        List<AuthorityMessage> authorityErrors) {

    @JsonNaming(SnakeCaseStrategy.class)
    public record AuthorityMessage(int code, String message) {
    }
}
