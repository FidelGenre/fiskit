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
import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.domain.invoice.InvalidInvoiceException;
import com.invoicing.domain.invoice.InvoiceConcept;
import com.invoicing.domain.invoice.PrintDetails;
import com.invoicing.domain.invoice.VatRateKind;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.domain.message.Message;
import java.math.BigDecimal;
import java.math.RoundingMode;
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

/** Translation between the public JSON (English, snake_case) and the domain model. */
@Component
public class InvoiceApiMapper {

    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    /** CondicionIVAReceptorId of a final consumer (RG 5616). */
    static final int FINAL_CONSUMER_CONDITION = 5;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** Path of each domain field in the public JSON, to report errors with the name the client sees. */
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
            Map.entry("amounts.vatRate", "amounts.vat_rate"),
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

    /** @throws com.invoicing.domain.invoice.InvalidInvoiceException if the data breaks the tax rules */
    public InvoiceData toInvoiceData(CreateInvoiceRequest payload, int pointOfSale) {
        VoucherKind type = payload.voucherType().toDomain();
        CreateInvoiceRequest.Amounts amounts = payload.amounts();
        List<VatLine> breakdown = list(payload.vatBreakdown(),
                vat -> new VatLine(vat.rate().toDomain(), vat.taxableBase(), vat.amount()));
        Amounts domainAmounts;
        if (amounts == null) {
            throw new InvalidInvoiceException("amounts", Message.of("field.required", "amounts"));
        } else if (onlyTotal(amounts, breakdown) && amounts.total() != null) {
            // The shortcut: the API derives the rest from the total
            if (!type.itemizesVat()) {
                if (amounts.vatRate() != null) {
                    throw new InvalidInvoiceException("amounts.vatRate", Message.of("invoice.typeC.noVat"));
                }
                domainAmounts = new Amounts(amounts.total(), null, amounts.total(), null, null, null);
            } else if (amounts.vatRate() == null) {
                throw new InvalidInvoiceException("amounts.vatRate", Message.of("invoice.vatRate.required"));
            } else {
                VatRateKind rate = amounts.vatRate().toDomain();
                BigDecimal net = amounts.total().multiply(HUNDRED)
                        .divide(HUNDRED.add(rate.percentage()), 2, RoundingMode.HALF_UP);
                BigDecimal vat = amounts.total().subtract(net);
                domainAmounts = new Amounts(amounts.total(), null, net, null, null, vat);
                breakdown = List.of(new VatLine(rate, net, vat));
            }
        } else if (amounts.vatRate() != null) {
            throw new InvalidInvoiceException("amounts.vatRate", Message.of("invoice.vatRate.withDetail"));
        } else {
            domainAmounts = new Amounts(amounts.total(), amounts.untaxed(), amounts.net(), amounts.exempt(),
                    amounts.otherTaxes(), amounts.vat());
        }
        return new InvoiceData(
                pointOfSale,
                type,
                payload.concept() == null ? InvoiceConcept.PRODUCTS : payload.concept().toDomain(),
                payload.date() != null ? payload.date() : LocalDate.now(clock.withZone(ARGENTINA)),
                receiver(payload.receiver(), type),
                domainAmounts,
                breakdown,
                payload.servicePeriod() == null ? null : new ServicePeriod(
                        payload.servicePeriod().from(), payload.servicePeriod().to(),
                        payload.servicePeriod().paymentDueDate()),
                payload.currency() == null ? null
                        : new Currency(payload.currency().code(), payload.currency().exchangeRate()),
                list(payload.associatedVouchers(), voucher -> new AssociatedVoucher(
                        voucher.voucherType().toDomain(), voucher.pointOfSale(), voucher.number(),
                        voucher.issuerCuit(), voucher.date())));
    }

    /**
     * What the printed voucher shows beyond the tax data, or null if the request has none. The tax
     * authority does not receive it.
     */
    public PrintDetails toPrintDetails(CreateInvoiceRequest payload) {
        CreateInvoiceRequest.Receiver receiver = payload.receiver();
        PrintDetails details = new PrintDetails(
                receiver == null ? null : receiver.name(),
                receiver == null ? null : receiver.address(),
                receiver == null ? null : receiver.email(),
                list(payload.items(), item -> new PrintDetails.LineItem(item.description(), item.quantity(),
                        item.unitPrice())),
                payload.notes());
        return details.blank() ? null : details;
    }

    /** Without a receiver, a final consumer; dni and final_consumer default to the final consumer condition. */
    private static Receiver receiver(CreateInvoiceRequest.Receiver receiver, VoucherKind type) {
        if (receiver == null || receiver.documentType() == null) {
            // Only the name or address, for the PDF: still a final consumer without identification
            if (type.requiresIdentifiedReceiver()) {
                throw new InvalidInvoiceException("receiver", Message.of("receiver.requiredForA"));
            }
            return new Receiver(DocumentKind.FINAL_CONSUMER, 0, FINAL_CONSUMER_CONDITION);
        }
        DocumentKind kind = receiver.documentType().toDomain();
        boolean finalConsumer = kind == DocumentKind.FINAL_CONSUMER || kind == DocumentKind.DNI;
        Long number = receiver.documentNumber() != null ? receiver.documentNumber()
                : kind == DocumentKind.FINAL_CONSUMER ? Long.valueOf(0) : null;
        Integer condition = receiver.vatConditionId() != null ? receiver.vatConditionId()
                : finalConsumer ? Integer.valueOf(FINAL_CONSUMER_CONDITION) : null;
        if (number == null) {
            throw new InvalidInvoiceException("receiver.documentNumber",
                    Message.of("field.required", "receiver.document_number"));
        }
        if (condition == null) {
            throw new InvalidInvoiceException("receiver.vatConditionId", Message.of("receiver.vatCondition.required"));
        }
        return new Receiver(kind, number, condition);
    }

    private static boolean onlyTotal(CreateInvoiceRequest.Amounts amounts, List<VatLine> breakdown) {
        return amounts.net() == null && amounts.vat() == null && amounts.untaxed() == null
                && amounts.exempt() == null && amounts.otherTaxes() == null && breakdown.isEmpty();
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

    /** Public path of a domain field, for example receiver.documentNumber to receiver.document_number. */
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
