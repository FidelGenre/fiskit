package com.invoicing.infrastructure.document;

import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.PrintableInvoice;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

/**
 * The QR code the tax authority requires on printed vouchers (RG 4291): a link to its verification site
 * with the voucher data as base64 JSON.
 */
final class VoucherQr {

    static final String VERIFY_URL = "https://www.afip.gob.ar/fe/qr/?p=";

    private VoucherQr() {
    }

    static String url(PrintableInvoice printable) {
        return VERIFY_URL + Base64.getEncoder().encodeToString(json(printable).getBytes(StandardCharsets.UTF_8));
    }

    static String json(PrintableInvoice printable) {
        Invoice invoice = printable.invoice();
        InvoiceData data = printable.data();
        return String.format(Locale.ROOT, "{\"ver\":1,\"fecha\":\"%s\",\"cuit\":%d,\"ptoVta\":%d,\"tipoCmp\":%d,"
                        + "\"nroCmp\":%d,\"importe\":%s,\"moneda\":\"%s\",\"ctz\":%s,\"tipoDocRec\":%d,"
                        + "\"nroDocRec\":%d,\"tipoCodAut\":\"E\",\"codAut\":%s}",
                data.date(), printable.issuerCuit(), invoice.pointOfSale(), invoice.type().code(), invoice.number(),
                data.amounts().total().toPlainString(), data.currency().code(),
                data.currency().exchangeRate().stripTrailingZeros().toPlainString(),
                data.receiver().documentType().code(), data.receiver().documentNumber(), invoice.cae());
    }
}
