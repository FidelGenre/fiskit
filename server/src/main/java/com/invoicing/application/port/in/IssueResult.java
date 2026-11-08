package com.invoicing.application.port.in;

import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.VoucherKind;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Result of issuing an invoice.
 *
 * @param number voucher number; only set if authorized
 * @param cae only set if authorized
 * @param caeDueDate only set if authorized
 * @param errors reasons for the tax authority rejection
 */
public record IssueResult(
        UUID invoiceId,
        InvoiceStatus status,
        int pointOfSale,
        VoucherKind type,
        Long number,
        String cae,
        LocalDate caeDueDate,
        List<AuthorityMessage> observations,
        List<AuthorityMessage> errors) {

    public static IssueResult from(Invoice invoice) {
        boolean authorized = invoice.status() == InvoiceStatus.AUTHORIZED;
        return new IssueResult(
                invoice.id(),
                invoice.status(),
                invoice.pointOfSale(),
                invoice.type(),
                authorized ? invoice.number() : null,
                invoice.cae(),
                invoice.caeDueDate(),
                invoice.observations(),
                invoice.errors());
    }
}
