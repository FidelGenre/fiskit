package com.invoicing.presentation.rest.v1.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * Body of POST /v1/invoices, in snake_case. Only the presence of fields is validated here; the tax
 * rules are applied by the domain.
 *
 * <p>Only voucher_type and amounts.total are always required; the rest has defaults for the most common
 * case, and sending it explicitly works as always.
 *
 * @param pointOfSale if omitted, the default point of sale configured in the dashboard
 * @param concept if omitted, products
 * @param date if omitted, today's date in Argentina
 * @param receiver if omitted, a final consumer without identification (not allowed for type A)
 */
@JsonNaming(SnakeCaseStrategy.class)
public record CreateInvoiceRequest(
        @Schema(description = "ARCA point of sale for web services. If omitted, the default one chosen in the dashboard.", example = "1")
        Integer pointOfSale,
        @Schema(description = "Voucher type: A to a VAT-registered company, B to a final consumer or monotributista, C if you are a monotributista.", example = "invoice_c")
        @NotNull VoucherType voucherType,
        @Schema(description = "What is being invoiced. If omitted, products. Services require service_period.", example = "products")
        Concept concept,
        @Schema(description = "Voucher date, YYYY-MM-DD. If omitted, today in Argentina.", example = "2026-11-10")
        LocalDate date,
        @Schema(description = "Who receives the voucher. If omitted, a final consumer without identification (not allowed for type A).")
        @Valid Receiver receiver,
        @NotNull @Valid Amounts amounts,
        @Schema(description = "VAT by rate, for types A and B. Not needed if you send amounts.vat_rate.")
        List<@NotNull @Valid VatItem> vatBreakdown,
        @Schema(description = "Billed period, required for services.")
        @Valid ServicePeriod servicePeriod,
        @Schema(description = "Only for vouchers in a foreign currency. If omitted, Argentine pesos.")
        @Valid Currency currency,
        @Schema(description = "For credit and debit notes: the voucher they modify.")
        List<@NotNull @Valid AssociatedVoucher> associatedVouchers,
        @Schema(description = "Lines shown on the PDF. Optional and not sent to ARCA: the amounts that count are the ones in `amounts`. Prices with VAT for B and C, without VAT for A.")
        @Size(max = 100) List<@NotNull @Valid Item> items,
        @Schema(description = "Free text shown on the PDF. Not sent to ARCA.", example = "Pedido #8812")
        @Size(max = 1000) String notes) {

    @JsonNaming(SnakeCaseStrategy.class)
    public record Item(
            @Schema(description = "What was sold.", example = "Plan mensual")
            @NotBlank @Size(max = 300) String description,
            @Schema(description = "If omitted, 1.", example = "1")
            @Positive BigDecimal quantity,
            @Schema(description = "Unit price.", example = "1500")
            @NotNull @PositiveOrZero BigDecimal unitPrice) {
    }

    /**
     * @param documentNumber may be omitted for final_consumer
     * @param vatConditionId the tax authority's CondicionIVAReceptorId (RG 5616); may be omitted for dni and
     *     final_consumer, which are final consumers (5)
     */
    @JsonNaming(SnakeCaseStrategy.class)
    public record Receiver(
            @Schema(description = "Type of the receiver's document. If omitted, a final consumer without identification.", example = "dni")
            DocumentType documentType,
            @Schema(description = "Document number without dashes. Not needed for final_consumer.", example = "30111222")
            Long documentNumber,
            @Schema(description = "ARCA's receiver VAT condition (RG 5616): 1 VAT-registered, 4 exempt, 5 final consumer, 6 monotributista. If omitted for dni or final_consumer, 5.", example = "5")
            Integer vatConditionId,
            @Schema(description = "Name or company name, shown on the PDF.", example = "Juan Pérez")
            @Size(max = 200) String name,
            @Schema(description = "Address, shown on the PDF.")
            @Size(max = 300) String address,
            @Schema(description = "The customer's email, kept with the invoice.", example = "juan@example.com")
            @Email @Size(max = 254) String email) {
    }

    /**
     * @param vatRate shortcut instead of net, vat and vat_breakdown: with only the total and this rate,
     *     the API computes the taxed net, the VAT and the breakdown. Types A and B only
     */
    @JsonNaming(SnakeCaseStrategy.class)
    public record Amounts(
            @Schema(description = "Voucher total. With only the total (and vat_rate for A and B) the API computes the rest.", example = "1500")
            @NotNull BigDecimal total,
            @Schema(description = "Untaxed amount (ImpTotConc). Types A and B.")
            BigDecimal untaxed,
            @Schema(description = "Taxed net (ImpNeto). For type C, equal to the total.")
            BigDecimal net,
            @Schema(description = "Exempt amount (ImpOpEx). Types A and B.")
            BigDecimal exempt,
            @Schema(description = "Other taxes (ImpTrib). Not supported yet: send 0 or omit it.")
            BigDecimal otherTaxes,
            @Schema(description = "Total VAT (ImpIVA). Types A and B.")
            BigDecimal vat,
            @Schema(description = "Shortcut for types A and B: send only total and this rate, and the API computes net, vat and vat_breakdown.", example = "21")
            VatRate vatRate) {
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
