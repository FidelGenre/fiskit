package com.invoicing.application.usecase;

import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.AuthorityInvoicingPort;
import com.invoicing.application.port.out.AuthorityInvoicingPort.RegisteredVoucher;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.VoucherKind;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Resuelve facturas que pudieron llegar a la autoridad fiscal sin que se conozca el resultado. Lo usan
 * la emisión (al reintentar) y el reconciliador en segundo plano, así ambos aplican la misma regla.
 *
 * <p>Debe ejecutarse con el bloqueo de numeración tomado: si no, otra emisión podría usar el número
 * mientras se consulta.
 */
final class Reconciler {

    private final AuthorityInvoicingPort wsfe;
    private final InvoiceRepository invoices;

    Reconciler(AuthorityInvoicingPort wsfe, InvoiceRepository invoices) {
        this.wsfe = wsfe;
        this.invoices = invoices;
    }

    /**
     * Consulta el número en la autoridad fiscal. Devuelve AUTHORIZED si el comprobante registrado es
     * este, o PENDING sin número si no existe o es otro, y entonces se puede volver a emitir.
     *
     * @throws com.facturacion.application.port.out.FacturacionAutoridadException si la consulta falla;
     *     la factura queda como estaba
     */
    Invoice reconcile(UUID tenantId, UUID invoiceId, DecryptedCredential credential, AccessTicket ticket,
            int pointOfSale, VoucherKind type, long number, Fingerprint fingerprint) {
        Optional<RegisteredVoucher> registered = wsfe.query(ticket, credential, pointOfSale, type, number);

        if (registered.isPresent() && fingerprint.matches(registered.get())) {
            RegisteredVoucher voucher = registered.get();
            return invoices.registerAuthorization(tenantId, invoiceId, number,
                    voucher.cae(), voucher.caeDueDate(), List.of());
        }
        String reason = registered.isPresent()
                ? "La autoridad fiscal registra otro comprobante con el número " + number
                : "La autoridad fiscal no registra el comprobante número " + number;
        return invoices.releaseNumber(tenantId, invoiceId, reason);
    }

    /**
     * Clave del bloqueo: la autoridad fiscal numera de forma correlativa por ambiente, CUIT, punto de
     * venta y tipo de comprobante.
     */
    static String numberingKey(DecryptedCredential credential, int pointOfSale, VoucherKind type) {
        return String.join(":", "wsfe", credential.environment().name(), Long.toString(credential.cuit()),
                Integer.toString(pointOfSale), Integer.toString(type.code()));
    }

    /** Datos con los que se reconoce que el comprobante registrado en la autoridad fiscal es el nuestro. */
    record Fingerprint(int documentType, long documentNumber, LocalDate date, BigDecimal total) {

        static Fingerprint of(InvoiceData data) {
            return new Fingerprint(data.receiver().documentType().code(), data.receiver().documentNumber(),
                    data.date(), data.amounts().total());
        }

        static Fingerprint of(InvoiceRepository.InvoiceToReconcile invoice) {
            return new Fingerprint(invoice.documentType(), invoice.documentNumber(), invoice.date(), invoice.total());
        }

        boolean matches(RegisteredVoucher registered) {
            return registered.documentType() == documentType
                    && registered.documentNumber() == documentNumber
                    && date.equals(registered.date())
                    && registered.total().compareTo(total) == 0;
        }
    }
}
