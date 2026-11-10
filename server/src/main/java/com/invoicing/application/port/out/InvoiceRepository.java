package com.invoicing.application.port.out;

import com.invoicing.application.command.TenantContext;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.PrintDetails;
import com.invoicing.domain.invoice.VoucherKind;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Invoice persistence. Each operation commits its own transaction and records the matching event in
 * the history. Disallowed status transitions fail.
 */
public interface InvoiceRepository {

    /**
     * Registers the invoice as PENDING, or returns the existing one if the idempotency key was already
     * used with the same data.
     *
     * @throws IdempotencyConflictException if the key was already used with other data
     */
    Invoice register(TenantContext context, UUID credentialId, String idempotencyKey, InvoiceData data);

    /** The invoice created earlier with that idempotency key, in the request's environment. */
    Optional<Invoice> findByIdempotencyKey(TenantContext context, String idempotencyKey);

    Invoice get(UUID tenantId, UUID invoiceId);

    /** The tenant's invoice, only if it belongs to the request's environment. */
    Optional<Invoice> find(TenantContext context, UUID invoiceId);

    /**
     * Stores what the printed voucher shows beyond the tax data. Only the first time: a retry with the
     * same idempotency key does not change it.
     */
    void saveDetails(UUID tenantId, UUID invoiceId, PrintDetails details);

    /** Records in the history that the voucher was emailed to {@code recipient}. */
    void recordEmail(UUID tenantId, UUID invoiceId, String recipient);

    /** How many times the voucher was emailed. */
    int emailsSent(UUID tenantId, UUID invoiceId);

    /** The invoice with the data it was issued with, to print it. */
    Optional<StoredInvoice> findStored(TenantContext context, UUID invoiceId);

    /** @param details null if the invoice was issued without them */
    record StoredInvoice(Invoice invoice, UUID credentialId, InvoiceData data, PrintDetails details) {
    }

    /**
     * Issues the PENDING invoice again in the background at {@code at}, counting one more attempt. Only
     * invoices with an idempotency key: without it the client may have issued it again on its own.
     */
    void scheduleRetry(UUID tenantId, UUID invoiceId, Instant at);

    /** PENDING to FAILED: the background retries gave up. */
    Invoice markFailed(UUID tenantId, UUID invoiceId, String reason);

    /** PENDING invoices of every tenant whose background retry is due. */
    List<DueRetry> findDueRetries(Instant now, int limit);

    /** @param attempts background attempts already scheduled */
    record DueRetry(UUID tenantId, UUID invoiceId, Environment environment, int attempts, Instant createdAt) {
    }

    /** PENDING to PROCESSING, with the number that will be requested from the tax authority. */
    Invoice assignNumber(UUID tenantId, UUID invoiceId, long number);

    /** PROCESSING or RECONCILING to AUTHORIZED. */
    Invoice registerAuthorization(UUID tenantId, UUID invoiceId, long number, String cae,
            LocalDate caeDueDate, List<AuthorityMessage> observations);

    /** PROCESSING to REJECTED. Releases the number, which the tax authority did not consume. */
    Invoice registerRejection(UUID tenantId, UUID invoiceId, List<AuthorityMessage> errors, List<AuthorityMessage> observations);

    /** PROCESSING to RECONCILING. Keeps the number to query it later. */
    Invoice markForReconciliation(UUID tenantId, UUID invoiceId, String reason);

    /** PROCESSING or RECONCILING to PENDING, when it is known that the tax authority did not authorize that number. */
    Invoice releaseNumber(UUID tenantId, UUID invoiceId, String reason);

    /** Records a failure in the history without changing the status. */
    void registerFailure(UUID tenantId, UUID invoiceId, String authorityOperation, String code, String message);

    /**
     * Invoices from every tenant left in PROCESSING or RECONCILING with no changes since before
     * {@code before}: the ones that may have reached the tax authority with an unknown result.
     */
    List<InvoiceToReconcile> findToReconcile(Instant before, int limit);

    /** What is needed to query the voucher and recognize it, without depending on the original request. */
    record InvoiceToReconcile(
            UUID tenantId,
            UUID invoiceId,
            Environment environment,
            int pointOfSale,
            VoucherKind type,
            int documentType,
            long documentNumber,
            LocalDate date,
            BigDecimal total) {
    }
}
