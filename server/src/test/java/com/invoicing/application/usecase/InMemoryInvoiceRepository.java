package com.invoicing.application.usecase;

import static com.invoicing.domain.invoice.InvoiceStatus.AUTHORIZED;
import static com.invoicing.domain.invoice.InvoiceStatus.PENDING;
import static com.invoicing.domain.invoice.InvoiceStatus.PROCESSING;
import static com.invoicing.domain.invoice.InvoiceStatus.RECONCILING;
import static com.invoicing.domain.invoice.InvoiceStatus.REJECTED;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.IdempotencyConflictException;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.AuthorityMessage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Repository double with the same allowed transitions as the JDBC adapter. */
class InMemoryInvoiceRepository implements InvoiceRepository {

    final Map<UUID, Invoice> invoices = new HashMap<>();
    final List<String> history = new ArrayList<>();
    private final Map<String, UUID> byKey = new HashMap<>();
    private final Map<UUID, InvoiceData> dataByInvoice = new HashMap<>();
    private final Map<UUID, TenantContext> contextByInvoice = new HashMap<>();

    @Override
    public Invoice register(TenantContext context, UUID credentialId, String idempotencyKey, InvoiceData data) {
        if (idempotencyKey != null && byKey.containsKey(idempotencyKey)) {
            UUID id = byKey.get(idempotencyKey);
            if (!dataByInvoice.get(id).equals(data)) {
                throw new IdempotencyConflictException(idempotencyKey);
            }
            return invoices.get(id);
        }
        Invoice next = new Invoice(UUID.randomUUID(), PENDING, data.pointOfSale(), data.type(),
                null, null, null, List.of(), List.of());
        invoices.put(next.id(), next);
        dataByInvoice.put(next.id(), data);
        contextByInvoice.put(next.id(), context);
        credentialByInvoice.put(next.id(), credentialId);
        if (idempotencyKey != null) {
            byKey.put(idempotencyKey, next.id());
        }
        history.add("CREATED");
        return next;
    }

    @Override
    public java.util.Optional<Invoice> findByIdempotencyKey(TenantContext context, String idempotencyKey) {
        return java.util.Optional.ofNullable(byKey.get(idempotencyKey)).map(invoices::get);
    }

    @Override
    public Invoice get(UUID tenantId, UUID invoiceId) {
        return invoices.get(invoiceId);
    }

    @Override
    public java.util.Optional<Invoice> find(TenantContext context, UUID invoiceId) {
        return java.util.Optional.ofNullable(invoices.get(invoiceId));
    }

    final Map<UUID, Integer> emails = new HashMap<>();

    @Override
    public void recordEmail(UUID tenantId, UUID invoiceId, String recipient) {
        emails.merge(invoiceId, 1, Integer::sum);
    }

    @Override
    public int emailsSent(UUID tenantId, UUID invoiceId) {
        return emails.getOrDefault(invoiceId, 0);
    }

    final Map<UUID, java.time.Instant> retries = new HashMap<>();

    @Override
    public void scheduleRetry(UUID tenantId, UUID invoiceId, java.time.Instant at) {
        if (invoices.get(invoiceId).status() == PENDING) {
            retries.put(invoiceId, at);
        }
    }

    @Override
    public Invoice markFailed(UUID tenantId, UUID invoiceId, String reason) {
        Invoice current = invoices.get(invoiceId);
        Invoice failed = new Invoice(current.id(), com.invoicing.domain.invoice.InvoiceStatus.FAILED,
                current.pointOfSale(), current.type(), null, null, null, current.observations(), current.errors());
        invoices.put(invoiceId, failed);
        retries.remove(invoiceId);
        history.add("FAILED " + reason);
        return failed;
    }

    @Override
    public List<DueRetry> findDueRetries(java.time.Instant now, int limit) {
        return retries.entrySet().stream()
                .filter(e -> !e.getValue().isAfter(now) && invoices.get(e.getKey()).status() == PENDING)
                .map(e -> new DueRetry(contextByInvoice.get(e.getKey()).tenantId(), e.getKey(),
                        contextByInvoice.get(e.getKey()).environment(), 1, now))
                .limit(limit)
                .toList();
    }

    final Map<UUID, com.invoicing.domain.invoice.PrintDetails> details = new HashMap<>();
    final Map<UUID, UUID> credentialByInvoice = new HashMap<>();

    @Override
    public void saveDetails(UUID tenantId, UUID invoiceId, com.invoicing.domain.invoice.PrintDetails value) {
        if (value != null && !value.blank()) {
            details.putIfAbsent(invoiceId, value);
        }
    }

    @Override
    public java.util.Optional<StoredInvoice> findStored(TenantContext context, UUID invoiceId) {
        return find(context, invoiceId).map(invoice -> new StoredInvoice(invoice,
                credentialByInvoice.get(invoiceId), dataByInvoice.get(invoiceId), details.get(invoiceId)));
    }

    @Override
    public Invoice assignNumber(UUID tenantId, UUID invoiceId, long number) {
        return transition(invoiceId, Set.of(PENDING), PROCESSING, f -> with(f, PROCESSING, number, null, null, List.of(), List.of()));
    }

    @Override
    public Invoice registerAuthorization(UUID tenantId, UUID invoiceId, long number, String cae,
            LocalDate caeDueDate, List<AuthorityMessage> observations) {
        return transition(invoiceId, Set.of(PROCESSING, RECONCILING), AUTHORIZED,
                f -> with(f, AUTHORIZED, number, cae, caeDueDate, observations, List.of()));
    }

    @Override
    public Invoice registerRejection(UUID tenantId, UUID invoiceId, List<AuthorityMessage> errors,
            List<AuthorityMessage> observations) {
        return transition(invoiceId, Set.of(PROCESSING), REJECTED,
                f -> with(f, REJECTED, null, null, null, observations, errors));
    }

    @Override
    public Invoice markForReconciliation(UUID tenantId, UUID invoiceId, String reason) {
        return transition(invoiceId, Set.of(PROCESSING), RECONCILING,
                f -> with(f, RECONCILING, f.number(), null, null, List.of(), List.of()));
    }

    @Override
    public Invoice releaseNumber(UUID tenantId, UUID invoiceId, String reason) {
        return transition(invoiceId, Set.of(PROCESSING, RECONCILING), PENDING,
                f -> with(f, PENDING, null, null, null, List.of(), List.of()));
    }

    @Override
    public void registerFailure(UUID tenantId, UUID invoiceId, String authorityOperation, String code, String message) {
        history.add("AUTHORITY_ERROR " + authorityOperation);
    }

    /** Ignores age: in these tests every in-flight invoice is considered abandoned. */
    @Override
    public List<InvoiceToReconcile> findToReconcile(java.time.Instant before, int limit) {
        return invoices.values().stream()
                .filter(f -> f.status() == PROCESSING || f.status() == RECONCILING)
                .limit(limit)
                .map(f -> {
                    InvoiceData data = dataByInvoice.get(f.id());
                    TenantContext context = contextByInvoice.get(f.id());
                    return new InvoiceToReconcile(context.tenantId(), f.id(), context.environment(),
                            data.pointOfSale(), data.type(), data.receiver().documentType().code(),
                            data.receiver().documentNumber(), data.date(), data.amounts().total());
                })
                .toList();
    }

    private Invoice transition(UUID id, Set<InvoiceStatus> allowed, InvoiceStatus next, UnaryOperator<Invoice> change) {
        Invoice current = invoices.get(id);
        if (!allowed.contains(current.status())) {
            throw new IllegalStateException("Transition not allowed: " + current.status() + " a " + next);
        }
        Invoice changed = change.apply(current);
        invoices.put(id, changed);
        history.add(current.status() + "->" + next);
        return changed;
    }

    private static Invoice with(Invoice f, InvoiceStatus status, Long number, String cae, LocalDate dueDate,
            List<AuthorityMessage> observations, List<AuthorityMessage> errors) {
        return new Invoice(f.id(), status, f.pointOfSale(), f.type(), number, cae, dueDate, observations, errors);
    }
}
