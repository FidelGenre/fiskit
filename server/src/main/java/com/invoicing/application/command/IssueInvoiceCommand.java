package com.invoicing.application.command;

import com.invoicing.domain.message.Message;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.InvalidInvoiceException;
import com.invoicing.domain.invoice.PrintDetails;
import java.util.Objects;

/**
 * Request to issue an invoice.
 *
 * @param idempotencyKey optional. Repeating the request with the same key returns the same invoice
 *     or resumes issuing it, without creating another voucher at the tax authority.
 * @param details optional data for the printed voucher (receiver's name, items, notes); the tax
 *     authority does not receive it
 */
public record IssueInvoiceCommand(String idempotencyKey, InvoiceData data, PrintDetails details) {

    public IssueInvoiceCommand {
        Objects.requireNonNull(data, "data");
        if (idempotencyKey != null && (idempotencyKey.isBlank() || idempotencyKey.length() > 255)) {
            throw new InvalidInvoiceException("idempotencyKey", Message.of("idempotency.key.length"));
        }
    }

    public IssueInvoiceCommand(String idempotencyKey, InvoiceData data) {
        this(idempotencyKey, data, null);
    }
}
