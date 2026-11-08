package com.invoicing.presentation.rest.v1.mapper;

import com.invoicing.application.port.in.IssueResult;
import com.invoicing.domain.invoice.VatLine;
import com.invoicing.domain.invoice.AssociatedVoucher;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.Amounts;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.Currency;
import com.invoicing.domain.invoice.ServicePeriod;
import com.invoicing.domain.invoice.Receiver;
import com.invoicing.presentation.rest.v1.dto.CreateInvoiceRequest;
import com.invoicing.presentation.rest.v1.dto.InvoiceResponse;
import com.invoicing.presentation.rest.v1.dto.VoucherType;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/** Traducción entre el JSON público (inglés, snake_case) y el modelo de dominio. */
@Component
public class InvoiceApiMapper {

    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");

    /** Ruta de cada campo del dominio en el JSON público, para informar errores con el nombre que ve el cliente. */
    private static final Map<String, String> API_FIELDS = Map.ofEntries(
            Map.entry("pointOfSale", "point_of_sale"),
            Map.entry("type", "voucher_type"),
            Map.entry("concept", "concept"),
            Map.entry("date", "date"),
            Map.entry("receiver", "receiver"),
            Map.entry("receiver.documentType", "receiver.document_type"),
            Map.entry("receiver.documentNumber", "receiver.document_number"),
            Map.entry("receiver.vatConditionId", "receiver.vat_condition_id"),
            Map.entry("amounts", "amounts"),
            Map.entry("amounts.total", "amounts.total"),
            Map.entry("amounts.untaxed", "amounts.untaxed"),
            Map.entry("amounts.net", "amounts.net"),
            Map.entry("amounts.exempt", "amounts.exempt"),
            Map.entry("amounts.otherTaxes", "amounts.other_taxes"),
            Map.entry("amounts.vat", "amounts.vat"),
            Map.entry("vatBreakdown", "vat_breakdown"),
            Map.entry("vatBreakdown.rate", "vat_breakdown.rate"),
            Map.entry("vatBreakdown.taxableBase", "vat_breakdown.taxable_base"),
            Map.entry("vatBreakdown.amount", "vat_breakdown.amount"),
            Map.entry("servicePeriod", "service_period"),
            Map.entry("servicePeriod.until", "service_period.to"),
            Map.entry("currency.code", "currency.code"),
            Map.entry("currency.exchangeRate", "currency.exchange_rate"),
            Map.entry("associatedVouchers.type", "associated_vouchers.voucher_type"),
            Map.entry("associatedVouchers.pointOfSale", "associated_vouchers.point_of_sale"),
            Map.entry("associatedVouchers.number", "associated_vouchers.number"),
            Map.entry("associatedVouchers.issuerCuit", "associated_vouchers.issuer_cuit"),
            Map.entry("idempotencyKey", "Idempotency-Key"));

    private final Clock clock;

    public InvoiceApiMapper(Clock clock) {
        this.clock = clock;
    }

    /** @throws com.facturacion.domain.factura.FacturaInvalidaException si los datos no cumplen las reglas fiscales */
    public InvoiceData toInvoiceData(CreateInvoiceRequest payload, int pointOfSale) {
        CreateInvoiceRequest.Receiver receiver = payload.receiver();
        CreateInvoiceRequest.Amounts amounts = payload.amounts();
        return new InvoiceData(
                pointOfSale,
                payload.voucherType().toDomain(),
                payload.concept().toDomain(),
                payload.date() != null ? payload.date() : LocalDate.now(clock.withZone(ARGENTINA)),
                new Receiver(receiver.documentType().toDomain(), receiver.documentNumber(), receiver.vatConditionId()),
                new Amounts(amounts.total(), amounts.untaxed(), amounts.net(), amounts.exempt(),
                        amounts.otherTaxes(), amounts.vat()),
                list(payload.vatBreakdown(),
                        vat -> new VatLine(vat.rate().toDomain(), vat.taxableBase(), vat.amount())),
                payload.servicePeriod() == null ? null : new ServicePeriod(
                        payload.servicePeriod().from(), payload.servicePeriod().to(),
                        payload.servicePeriod().paymentDueDate()),
                payload.currency() == null ? null
                        : new Currency(payload.currency().code(), payload.currency().exchangeRate()),
                list(payload.associatedVouchers(), voucher -> new AssociatedVoucher(
                        voucher.voucherType().toDomain(), voucher.pointOfSale(), voucher.number(),
                        voucher.issuerCuit(), voucher.date())));
    }

    public InvoiceResponse toResponse(IssueResult result) {
        return new InvoiceResponse(
                result.invoiceId().toString(),
                "invoice",
                result.status().name().toLowerCase(Locale.ROOT),
                result.pointOfSale(),
                VoucherType.from(result.type()),
                result.number(),
                result.cae(),
                result.caeDueDate(),
                messages(result.observations()),
                messages(result.errors()));
    }

    /** Ruta pública de un campo del dominio, por ejemplo receptor.numeroDocumento a receiver.document_number. */
    public static String apiField(String domainField) {
        if (domainField == null) {
            return null;
        }
        return API_FIELDS.getOrDefault(domainField, toSnakeCase(domainField));
    }

    public static String toSnakeCase(String path) {
        return path.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    private static List<InvoiceResponse.AuthorityMessage> messages(List<AuthorityMessage> messages) {
        return messages.stream().map(m -> new InvoiceResponse.AuthorityMessage(m.code(), m.message())).toList();
    }

    private static <A, B> List<B> list(List<A> origin, Function<A, B> conversion) {
        return origin == null ? List.of() : origin.stream().map(conversion).toList();
    }
}
