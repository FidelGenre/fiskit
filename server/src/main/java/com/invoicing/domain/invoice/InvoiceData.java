package com.invoicing.domain.invoice;

import com.invoicing.domain.message.Message;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;

/**
 * Tax data of a voucher, unrelated to SOAP. A constructed object already satisfies the rules that can
 * be checked locally; the tax authority validates the rest.
 *
 * @param servicePeriod required if the concept includes services, null otherwise
 * @param currency if null, pesos
 */
public record InvoiceData(
        int pointOfSale,
        VoucherKind type,
        InvoiceConcept concept,
        LocalDate date,
        Receiver receiver,
        Amounts amounts,
        List<VatLine> vatBreakdown,
        ServicePeriod servicePeriod,
        Currency currency,
        List<AssociatedVoucher> associatedVouchers) {

    public InvoiceData {
        if (pointOfSale < 1 || pointOfSale > 99_999) {
            throw new InvalidInvoiceException("pointOfSale", Message.of("pointOfSale.range"));
        }
        required("type", type);
        required("concept", concept);
        required("date", date);
        required("receiver", receiver);
        required("amounts", amounts);
        vatBreakdown = vatBreakdown == null ? List.of() : List.copyOf(vatBreakdown);
        associatedVouchers = associatedVouchers == null ? List.of() : List.copyOf(associatedVouchers);
        currency = currency == null ? Currency.PESOS : currency;

        validatePeriod(concept, servicePeriod);
        validateVat(type, amounts, vatBreakdown);
        if (amounts.otherTaxes().signum() > 0) {
            throw new InvalidInvoiceException("amounts.otherTaxes", Message.of("invoice.otherTaxes.unsupported"));
        }
    }

    private static void validatePeriod(InvoiceConcept concept, ServicePeriod period) {
        if (concept.includesServices() && period == null) {
            throw new InvalidInvoiceException("servicePeriod", Message.of("invoice.servicePeriod.required"));
        }
        if (!concept.includesServices() && period != null) {
            throw new InvalidInvoiceException("servicePeriod", Message.of("invoice.servicePeriod.onlyServices"));
        }
    }

    private static void validateVat(VoucherKind type, Amounts amounts, List<VatLine> rates) {
        if (!type.itemizesVat()) {
            if (!rates.isEmpty() || amounts.vat().signum() != 0
                    || amounts.untaxed().signum() != 0 || amounts.exempt().signum() != 0) {
                throw new InvalidInvoiceException("amounts",
                        Message.of("invoice.typeC.noVat"));
            }
            return;
        }
        if (amounts.net().signum() > 0 && rates.isEmpty()) {
            throw new InvalidInvoiceException("vatBreakdown", Message.of("invoice.vat.missing"));
        }
        if (new HashSet<>(rates.stream().map(VatLine::rate).toList()).size() != rates.size()) {
            throw new InvalidInvoiceException("vatBreakdown", Message.of("invoice.vat.duplicateRate"));
        }
        if (sum(rates, VatLine::taxableBase).compareTo(amounts.net()) != 0) {
            throw new InvalidInvoiceException("vatBreakdown",
                    Message.of("invoice.vat.baseSum"));
        }
        if (sum(rates, VatLine::amount).compareTo(amounts.vat()) != 0) {
            throw new InvalidInvoiceException("vatBreakdown", Message.of("invoice.vat.amountSum"));
        }
    }

    private static BigDecimal sum(List<VatLine> rates, Function<VatLine, BigDecimal> field) {
        return rates.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static void required(String field, Object value) {
        if (value == null) {
            throw new InvalidInvoiceException(field, Message.of("field.required", field));
        }
    }
}
