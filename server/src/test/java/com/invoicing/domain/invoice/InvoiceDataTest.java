package com.invoicing.domain.invoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.support.TestInvoices;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class InvoiceDataTest {

    private static final LocalDate DATE = TestInvoices.DATE;
    private static final Receiver FINAL_CONSUMER = new Receiver(DocumentKind.FINAL_CONSUMER, 0, 5);

    @Test
    void validInvoiceNormalizesAmountsAndFillsDefaults() {
        InvoiceData data = new InvoiceData(1, VoucherKind.INVOICE_C, InvoiceConcept.PRODUCTS, DATE,
                FINAL_CONSUMER, new Amounts(new BigDecimal("50"), null, new BigDecimal("50.0"), null, null, null),
                null, null, null, null);

        assertThat(data.amounts().total()).isEqualByComparingTo("50").hasToString("50.00");
        assertThat(data.amounts().vat()).hasToString("0.00");
        assertThat(data.currency()).isEqualTo(Currency.PESOS);
        assertThat(data.vatBreakdown()).isEmpty();
    }

    @Test
    void receiverCuitMustHaveAValidCheckDigit() {
        assertInvalid("receiver.documentNumber", () -> new Receiver(DocumentKind.CUIT, 20111111113L, 1));
    }

    @Test
    void receiverVatConditionIsRequired() {
        assertInvalid("receiver.vatConditionId", () -> new Receiver(DocumentKind.CUIT, 20111111112L, 0));
    }

    @Test
    void totalMustBeTheSumOfTheParts() {
        assertInvalid("amounts.total", () -> new Amounts(
                new BigDecimal("121.01"), null, new BigDecimal("100"), null, null, new BigDecimal("21")));
    }

    @Test
    void amountsAllowOnlyTwoDecimals() {
        assertInvalid("amounts.net", () -> new Amounts(
                new BigDecimal("100.00"), null, new BigDecimal("100.001"), null, null, null));
    }

    @Test
    void vatMustMatchTheBreakdown() {
        assertInvalid("vatBreakdown", () -> new InvoiceData(1, VoucherKind.INVOICE_B, InvoiceConcept.PRODUCTS,
                DATE, FINAL_CONSUMER,
                new Amounts(new BigDecimal("121"), null, new BigDecimal("100"), null, null, new BigDecimal("21")),
                List.of(new VatLine(VatRateKind.VAT_21, new BigDecimal("100"), new BigDecimal("20"))),
                null, null, null));
    }

    @Test
    void taxedNetRequiresVatBreakdown() {
        assertInvalid("vatBreakdown", () -> new InvoiceData(1, VoucherKind.INVOICE_B, InvoiceConcept.PRODUCTS,
                DATE, FINAL_CONSUMER,
                new Amounts(new BigDecimal("100"), null, new BigDecimal("100"), null, null, null),
                null, null, null, null));
    }

    @Test
    void typeCVouchersDoNotItemizeVat() {
        assertInvalid("amounts", () -> new InvoiceData(1, VoucherKind.INVOICE_C, InvoiceConcept.PRODUCTS,
                DATE, FINAL_CONSUMER,
                new Amounts(new BigDecimal("121"), null, new BigDecimal("100"), null, null, new BigDecimal("21")),
                List.of(new VatLine(VatRateKind.VAT_21, new BigDecimal("100"), new BigDecimal("21"))),
                null, null, null));
    }

    @Test
    void servicesRequireAPeriod() {
        assertInvalid("servicePeriod", () -> new InvoiceData(1, VoucherKind.INVOICE_C, InvoiceConcept.SERVICES,
                DATE, FINAL_CONSUMER,
                new Amounts(new BigDecimal("10"), null, new BigDecimal("10"), null, null, null),
                null, null, null, null));
    }

    @Test
    void pesosHaveExchangeRateOne() {
        assertInvalid("currency.exchangeRate", () -> new Currency("PES", new BigDecimal("2")));
    }

    private static void assertInvalid(String field, Executable construction) {
        assertThatThrownBy(construction::execute)
                .isInstanceOfSatisfying(InvalidInvoiceException.class, e -> assertThat(e.field()).isEqualTo(field));
    }
}
