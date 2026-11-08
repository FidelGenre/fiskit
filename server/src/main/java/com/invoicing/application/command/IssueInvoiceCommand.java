package com.invoicing.application.command;

import com.invoicing.domain.message.Message;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.InvalidInvoiceException;
import java.util.Objects;

/**
 * Request to issue an invoice.
 *
 * @param idempotencyKey optional. Repeating the request with the same key returns the same invoice
 *     or resumes issuing it, without creating another voucher at the tax authority.
 */
public record IssueInvoiceCommand(String idempotencyKey, InvoiceData data) {

    public IssueInvoiceCommand {
        Objects.requireNonNull(data, "data");
        if (idempotencyKey != null && (idempotencyKey.isBlank() || idempotencyKey.length() > 255)) {
            throw new InvalidInvoiceException("idempotencyKey", Message.of("idempotency.key.length"));
        }
    }
}
