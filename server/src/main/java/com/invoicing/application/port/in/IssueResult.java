package com.invoicing.application.port.in;

import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.VoucherKind;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Resultado de emitir una factura.
 *
 * @param numero número de comprobante; solo informado si fue autorizada
 * @param cae solo informado si fue autorizada
 * @param caeVencimiento solo informado si fue autorizada
 * @param errores motivos del rechazo de la autoridad fiscal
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
