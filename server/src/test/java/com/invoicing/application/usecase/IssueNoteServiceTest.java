package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.invoicing.application.port.in.IssueNoteUseCase.Kind;
import com.invoicing.domain.invoice.Amounts;
import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.domain.invoice.InvoiceConcept;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.Receiver;
import com.invoicing.domain.invoice.VatLine;
import com.invoicing.domain.invoice.VatRateKind;
import com.invoicing.domain.invoice.VoucherKind;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class IssueNoteServiceTest {

    @Test
    void eachInvoiceGetsTheNoteOfItsLetter() {
        assertThat(IssueNoteService.noteType(VoucherKind.INVOICE_A, Kind.CREDIT)).isEqualTo(VoucherKind.CREDIT_NOTE_A);
        assertThat(IssueNoteService.noteType(VoucherKind.INVOICE_B, Kind.DEBIT)).isEqualTo(VoucherKind.DEBIT_NOTE_B);
        assertThat(IssueNoteService.noteType(VoucherKind.INVOICE_C, Kind.CREDIT)).isEqualTo(VoucherKind.CREDIT_NOTE_C);
    }

    @Test
    void aPartialNoteKeepsTheVatRatesAndAddsUpExactly() {
        // 1000 at 21 % and 333.33 at 10.5 %: the parts of a third never round to the total by themselves
        InvoiceData invoice = invoice(VoucherKind.INVOICE_A, new Amounts(new BigDecimal("1578.33"), null,
                new BigDecimal("1333.33"), null, null, new BigDecimal("245.00")), List.of(
                new VatLine(VatRateKind.VAT_21, new BigDecimal("1000.00"), new BigDecimal("210.00")),
                new VatLine(VatRateKind.VAT_10_5, new BigDecimal("333.33"), new BigDecimal("35.00"))));

        IssueNoteService.Scaled scaled = IssueNoteService.scale(invoice, new BigDecimal("526.11"));

        Amounts amounts = scaled.amounts();
        assertThat(amounts.total()).isEqualByComparingTo("526.11");
        assertThat(amounts.net().add(amounts.vat())).isEqualByComparingTo("526.11");
        assertThat(scaled.vat()).extracting(VatLine::rate).containsExactly(VatRateKind.VAT_21, VatRateKind.VAT_10_5);
        assertThat(scaled.vat().stream().map(VatLine::taxableBase).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(amounts.net());
        assertThat(scaled.vat().get(0).amount()).isEqualByComparingTo("70.00");
        // Building the note validates the same sums ARCA checks
        new InvoiceData(1, VoucherKind.CREDIT_NOTE_A, InvoiceConcept.PRODUCTS, LocalDate.of(2026, 11, 13),
                invoice.receiver(), amounts, scaled.vat(), null, null, List.of());
    }

    @Test
    void aTypeCNoteIsOnlyItsTotal() {
        InvoiceData invoice = invoice(VoucherKind.INVOICE_C, new Amounts(new BigDecimal("8900"), null,
                new BigDecimal("8900"), null, null, null), List.of());

        IssueNoteService.Scaled scaled = IssueNoteService.scale(invoice, new BigDecimal("1200.50"));

        assertThat(scaled.amounts().total()).isEqualByComparingTo("1200.50");
        assertThat(scaled.amounts().net()).isEqualByComparingTo("1200.50");
        assertThat(scaled.vat()).isEmpty();
    }

    private static InvoiceData invoice(VoucherKind type, Amounts amounts, List<VatLine> vat) {
        return new InvoiceData(1, type, InvoiceConcept.PRODUCTS, LocalDate.of(2026, 11, 7),
                new Receiver(DocumentKind.CUIT, 20111111112L, 1), amounts, vat, null, null, List.of());
    }
}
