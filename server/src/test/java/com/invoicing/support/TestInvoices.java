package com.invoicing.support;

import com.invoicing.domain.invoice.VatLine;
import com.invoicing.domain.invoice.InvoiceConcept;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.Amounts;
import com.invoicing.domain.invoice.Receiver;
import com.invoicing.domain.invoice.VatRateKind;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.domain.invoice.DocumentKind;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class TestInvoices {

    public static final long RECEIVER_CUIT = 20111111112L;
    public static final LocalDate DATE = LocalDate.of(2026, 11, 7);

    private TestInvoices() {
    }

    /** Factura A de productos: neto 100 + IVA 21% = 121. */
    public static InvoiceData invoiceA() {
        return invoiceA(new BigDecimal("100.00"));
    }

    public static InvoiceData invoiceA(BigDecimal net) {
        BigDecimal vat = net.multiply(new BigDecimal("0.21")).setScale(2);
        return new InvoiceData(
                1,
                VoucherKind.INVOICE_A,
                InvoiceConcept.PRODUCTS,
                DATE,
                new Receiver(DocumentKind.CUIT, RECEIVER_CUIT, 1),
                new Amounts(net.add(vat), null, net, null, null, vat),
                List.of(new VatLine(VatRateKind.VAT_21, net, vat)),
                null,
                null,
                List.of());
    }
}
