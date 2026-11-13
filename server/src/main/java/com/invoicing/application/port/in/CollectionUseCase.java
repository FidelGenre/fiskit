package com.invoicing.application.port.in;

import com.invoicing.application.command.TenantContext;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Invoices collected after they are issued: the company invoices, the customer pays later by transfer. It
 * follows which ones are still unpaid and reminds the customer by email.
 */
public interface CollectionUseCase {

    /**
     * Starts following an invoice until it is paid.
     *
     * @param dueDate when the customer should pay; null if there is no date
     * @param autoRemind email the customer once, the day after the due date, if it is still unpaid
     * @throws InvoiceNotFoundException if it does not exist in the context's environment
     * @throws InvalidDataException if autoRemind is on without a due date
     */
    void track(TenantContext context, UUID invoiceId, LocalDate dueDate, boolean autoRemind);

    /**
     * @param paid false to mark it as unpaid again
     * @throws InvoiceNotFoundException if it is not followed in the context's environment
     */
    void markPaid(TenantContext context, UUID invoiceId, boolean paid);

    /**
     * Emails the customer a friendly reminder with the invoice attached.
     *
     * @return the address it was sent to
     * @throws InvalidDataException if it is paid, has no customer email, got a reminder in the last day, or
     *     reached the limit of reminders
     */
    String remind(TenantContext context, UUID invoiceId);

    /** The scheduled job: sends the automatic reminders that are due. @return how many were sent */
    int sendDueReminders();
}
