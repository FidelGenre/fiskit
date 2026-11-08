package com.invoicing.domain.invoice;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;

/**
 * Datos fiscales de un comprobante, sin relación con SOAP. Un objeto construido ya cumple las
 * reglas que se pueden comprobar localmente; el resto las valida la autoridad fiscal.
 *
 * @param periodoServicio obligatorio si el concepto incluye servicios, null si no
 * @param moneda si es null, pesos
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
            throw new InvalidInvoiceException("pointOfSale", "El punto de venta debe estar entre 1 y 99999");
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
            throw new InvalidInvoiceException("amounts.otherTaxes", "Los tributos todavía no están soportados");
        }
    }

    private static void validatePeriod(InvoiceConcept concept, ServicePeriod period) {
        if (concept.includesServices() && period == null) {
            throw new InvalidInvoiceException("servicePeriod", "El período es obligatorio cuando hay servicios");
        }
        if (!concept.includesServices() && period != null) {
            throw new InvalidInvoiceException("servicePeriod", "El período solo se informa para servicios");
        }
    }

    private static void validateVat(VoucherKind type, Amounts amounts, List<VatLine> rates) {
        if (!type.itemizesVat()) {
            if (!rates.isEmpty() || amounts.vat().signum() != 0
                    || amounts.untaxed().signum() != 0 || amounts.exempt().signum() != 0) {
                throw new InvalidInvoiceException("amounts",
                        "Los comprobantes C no discriminan IVA: solo admiten importe neto");
            }
            return;
        }
        if (amounts.net().signum() > 0 && rates.isEmpty()) {
            throw new InvalidInvoiceException("vatBreakdown", "Hay importe neto gravado sin alícuotas de IVA");
        }
        if (new HashSet<>(rates.stream().map(VatLine::rate).toList()).size() != rates.size()) {
            throw new InvalidInvoiceException("vatBreakdown", "Cada tasa de IVA se informa una sola vez");
        }
        if (sum(rates, VatLine::taxableBase).compareTo(amounts.net()) != 0) {
            throw new InvalidInvoiceException("vatBreakdown",
                    "La suma de las bases imponibles debe ser igual al importe neto");
        }
        if (sum(rates, VatLine::amount).compareTo(amounts.vat()) != 0) {
            throw new InvalidInvoiceException("vatBreakdown", "La suma de los importes de IVA debe ser igual al IVA");
        }
    }

    private static BigDecimal sum(List<VatLine> rates, Function<VatLine, BigDecimal> field) {
        return rates.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static void required(String field, Object value) {
        if (value == null) {
            throw new InvalidInvoiceException(field, "El campo " + field + " es obligatorio");
        }
    }
}
