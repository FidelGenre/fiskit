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
 * Resolves invoices that may have reached the tax authority with an unknown result. Used by issuing
 * (on retry) and by the background reconciler, so both apply the same rule.
 *
 * <p>Must run with the numbering lock held: otherwise another issue could use the number while it is
 * being queried.
 */
final class Reconciler {

    private final AuthorityInvoicingPort wsfe;
    private final InvoiceRepository invoices;

    Reconciler(AuthorityInvoicingPort wsfe, InvoiceRepository invoices) {
        this.wsfe = wsfe;
        this.invoices = invoices;
    }

    /**
     * Queries the number at the tax authority. Returns AUTHORIZED if the registered voucher is this one,
     * or PENDING without a number if it does not exist or is a different one, so it can be issued again.
     *
     * @throws com.invoicing.application.port.out.AuthorityInvoicingException if the query fails;
     *     the invoice stays as it was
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
                ? "The tax authority has another voucher registered with number " + number
                : "The tax authority has no voucher registered with number " + number;
        return invoices.releaseNumber(tenantId, invoiceId, reason);
    }

    /**
     * Lock key: the tax authority numbers sequentially per environment, CUIT, point of sale and voucher
     * type.
     */
    static String numberingKey(DecryptedCredential credential, int pointOfSale, VoucherKind type) {
        return String.join(":", "wsfe", credential.environment().name(), Long.toString(credential.cuit()),
                Integer.toString(pointOfSale), Integer.toString(type.code()));
    }

    /** Data used to recognize that the voucher registered at the tax authority is ours. */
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
