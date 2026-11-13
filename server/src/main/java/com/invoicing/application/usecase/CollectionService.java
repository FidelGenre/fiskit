package com.invoicing.application.usecase;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.CollectionUseCase;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.InvoiceNotFoundException;
import com.invoicing.application.port.out.InvoiceCollectionRepository;
import com.invoicing.application.port.out.InvoiceCollectionRepository.Collection;
import com.invoicing.application.port.out.InvoiceCollectionRepository.DueReminder;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.domain.message.Message;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CollectionService implements CollectionUseCase {

    /** Reminders per invoice, so the feature cannot be used to flood a customer. */
    static final int MAX_REMINDERS = 5;
    /** At most one reminder a day for the same invoice. */
    static final Duration MIN_GAP = Duration.ofHours(24);
    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final int BATCH = 100;
    private static final Logger log = LoggerFactory.getLogger(CollectionService.class);

    private final InvoiceCollectionRepository collections;
    private final InvoiceRepository invoices;
    private final InvoiceDocumentService documents;
    private final Clock clock;
    private final com.invoicing.application.port.out.InvoiceBookRepository book;

    public CollectionService(InvoiceCollectionRepository collections, InvoiceRepository invoices,
            InvoiceDocumentService documents, com.invoicing.application.port.out.InvoiceBookRepository book,
            Clock clock) {
        this.book = book;
        this.collections = collections;
        this.invoices = invoices;
        this.documents = documents;
        this.clock = clock;
    }

    @Override
    public void track(TenantContext context, UUID invoiceId, LocalDate dueDate, boolean autoRemind) {
        if (autoRemind && dueDate == null) {
            throw new InvalidDataException("due_date", Message.of("collection.autoRemind.dueDate"));
        }
        invoices.find(context, invoiceId).orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
        collections.track(context.tenantId(), invoiceId, dueDate, autoRemind);
    }

    @Override
    public void markPaid(TenantContext context, UUID invoiceId, boolean paid) {
        followed(context, invoiceId);
        collections.markPaid(context.tenantId(), invoiceId, paid ? clock.instant() : null);
    }

    @Override
    public String remind(TenantContext context, UUID invoiceId) {
        Collection collection = followed(context, invoiceId);
        if (collection.paidAt() != null) {
            throw new InvalidDataException("id", Message.of("collection.reminder.paid"));
        }
        if (collection.remindersSent() >= MAX_REMINDERS) {
            throw new InvalidDataException("id", Message.of("collection.reminder.limit", MAX_REMINDERS));
        }
        Instant now = clock.instant();
        if (collection.lastReminderAt() != null && collection.lastReminderAt().plus(MIN_GAP).isAfter(now)) {
            throw new InvalidDataException("id", Message.of("collection.reminder.tooSoon"));
        }
        String corrected = invoices.findStored(context, invoiceId)
                .flatMap(stored -> book.customerEmail(context.tenantId(), context.environment(),
                        stored.data().receiver().documentType(), stored.data().receiver().documentNumber()))
                .orElse(null);
        String to = documents.sendReminder(context, invoiceId, collection.dueDate(), corrected);
        collections.recordReminder(context.tenantId(), invoiceId, now);
        return to;
    }

    @Override
    public int sendDueReminders() {
        int sent = 0;
        for (DueReminder due : collections.dueAutomaticReminders(LocalDate.now(clock.withZone(ARGENTINA)), BATCH)) {
            TenantContext context = new TenantContext(due.tenantId(), due.environment());
            try {
                remind(context, due.invoiceId());
                sent++;
            } catch (RuntimeException e) {
                // No customer email, or anything else: count it as done so it is not retried every day
                collections.recordReminder(due.tenantId(), due.invoiceId(), clock.instant());
                log.info("Automatic payment reminder skipped for invoice {}: {}", due.invoiceId(), e.getMessage());
            }
        }
        return sent;
    }

    /** The invoice's collection, checking it is in the context's environment. */
    private Collection followed(TenantContext context, UUID invoiceId) {
        invoices.find(context, invoiceId).orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
        return collections.find(context.tenantId(), invoiceId)
                .orElseThrow(() -> new InvalidDataException("id", Message.of("collection.notTracked")));
    }
}
