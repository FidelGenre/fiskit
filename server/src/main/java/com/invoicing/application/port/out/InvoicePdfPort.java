package com.invoicing.application.port.out;

import com.invoicing.domain.invoice.PrintableInvoice;

/** Renders the printed voucher, with the tax authority's QR code. */
public interface InvoicePdfPort {

    byte[] render(PrintableInvoice invoice);
}
