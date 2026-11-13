package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Invoices the company collects later: due date, payment and reminders to the customer. */
public interface InvoiceCollectionRepository {

    /** Starts following the invoice, or changes its due date and automatic reminder if already followed. */
    void track(UUID tenantId, UUID invoiceId, LocalDate dueDate, boolean autoRemind);

    Optional<Collection> find(UUID tenantId, UUID invoiceId);

    /** @param paidAt null to mark it as not paid again */
    void markPaid(UUID tenantId, UUID invoiceId, Instant paidAt);

    void recordReminder(UUID tenantId, UUID invoiceId, Instant at);

    /** Stops following the invoice, for example once it is cancelled with a credit note. */
    void untrack(UUID tenantId, UUID invoiceId);

    /**
     * Across every active company: unpaid, authorized invoices with the automatic reminder on, whose due date
     * is before {@code today} and that never got a reminder.
     */
    List<DueReminder> dueAutomaticReminders(LocalDate today, int limit);

    /** @param dueDate null if the company did not set one */
    record Collection(UUID invoiceId, LocalDate dueDate, boolean autoRemind, Instant paidAt, int remindersSent,
            Instant lastReminderAt) {
    }

    record DueReminder(UUID tenantId, UUID invoiceId, Environment environment) {
    }
}
