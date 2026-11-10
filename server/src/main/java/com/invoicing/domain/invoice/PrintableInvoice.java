package com.invoicing.domain.invoice;

import com.invoicing.domain.certificate.Environment;
import java.util.Objects;

/**
 * Everything the printed voucher shows. Only authorized vouchers are printed.
 *
 * @param profile the issuer's data; null if the company has not filled it in yet
 * @param details optional data sent with the invoice; null if none
 */
public record PrintableInvoice(
        Environment environment,
        long issuerCuit,
        IssuerProfile profile,
        Invoice invoice,
        InvoiceData data,
        PrintDetails details) {

    public PrintableInvoice {
        Objects.requireNonNull(environment, "environment");
        Objects.requireNonNull(invoice, "invoice");
        Objects.requireNonNull(data, "data");
        if (invoice.status() != InvoiceStatus.AUTHORIZED) {
            throw new IllegalArgumentException("Only authorized invoices are printed: " + invoice.id());
        }
        details = details == null ? new PrintDetails(null, null, null, null, null) : details;
    }
}
