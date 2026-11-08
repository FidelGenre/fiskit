package com.invoicing.presentation.rest.v1.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * Body of POST /v1/invoices, in snake_case. Only the presence of fields is validated here; the tax
 * rules are applied by the domain.
 *
 * @param pointOfSale if omitted, the default point of sale configured in the dashboard
 * @param date if omitted, today's date in Argentina
 */
@JsonNaming(SnakeCaseStrategy.class)
public record CreateInvoiceRequest(
        Integer pointOfSale,
        @NotNull VoucherType voucherType,
        @NotNull Concept concept,
        LocalDate date,
        @NotNull @Valid Receiver receiver,
        @NotNull @Valid Amounts amounts,
        List<@NotNull @Valid VatItem> vatBreakdown,
        @Valid ServicePeriod servicePeriod,
        @Valid Currency currency,
        List<@NotNull @Valid AssociatedVoucher> associatedVouchers) {

    /** @param vatConditionId the tax authority's CondicionIVAReceptorId (RG 5616) */
    @JsonNaming(SnakeCaseStrategy.class)
    public record Receiver(
            @NotNull DocumentType documentType, @NotNull Long documentNumber, @NotNull Integer vatConditionId) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    public record Amounts(
            @NotNull BigDecimal total,
            BigDecimal untaxed,
            BigDecimal net,
            BigDecimal exempt,
            BigDecimal otherTaxes,
            BigDecimal vat) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    public record VatItem(@NotNull VatRate rate, @NotNull BigDecimal taxableBase, @NotNull BigDecimal amount) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    public record ServicePeriod(@NotNull LocalDate from, @NotNull LocalDate to, @NotNull LocalDate paymentDueDate) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    public record Currency(@NotNull String code, @NotNull BigDecimal exchangeRate) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    public record AssociatedVoucher(
            @NotNull VoucherType voucherType,
            @NotNull Integer pointOfSale,
            @NotNull Long number,
            Long issuerCuit,
            LocalDate date) {
    }
}
