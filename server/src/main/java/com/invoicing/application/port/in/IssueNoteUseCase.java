package com.invoicing.application.port.in;

import com.invoicing.application.command.TenantContext;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Credit and debit notes on an invoice, made from the dashboard without retyping it: same receiver, concept and
 * VAT rates, associated to the original.
 */
public interface IssueNoteUseCase {

    /** The idempotency key of the credit note that cancels the whole invoice; at most one is authorized. */
    static String fullCreditKey(UUID invoiceId) {
        return "full-credit:" + invoiceId;
    }

    /**
     * @param amount the note's total; null for a credit note on the whole invoice (it cancels it)
     * @param description the line shown on the PDF; null for a default one
     * @param emailCustomer send the note to the email the invoice was issued with
     * @param idempotencyKey a retry with the same key never issues a second note
     * @throws InvoiceNotFoundException if the invoice does not exist in the context's environment
     * @throws InvalidDataException if it is not an authorized invoice, was already cancelled, or the amount is
     *     not positive or (for a credit note) more than the invoice
     */
    IssueResult issue(TenantContext context, UUID invoiceId, Kind kind, BigDecimal amount, String description,
            boolean emailCustomer, String idempotencyKey);

    enum Kind {
        CREDIT,
        DEBIT
    }
}
