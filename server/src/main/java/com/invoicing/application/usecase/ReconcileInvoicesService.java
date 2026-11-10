package com.invoicing.application.usecase;

import com.invoicing.application.port.in.ReconcileInvoicesUseCase;
import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.application.port.out.NumberingLockPort;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.InvoiceRepository.InvoiceToReconcile;
import com.invoicing.application.port.out.AuthorityInvoicingPort;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AuthorityService;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.Invoice;
import java.time.Clock;
import java.time.Duration;

/**
 * Background reconciliation. Without it, an invoice with an uncertain result was only resolved if the
 * client retried with the same idempotency key.
 *
 * <p>Concurrency: each invoice is processed under the same numbering lock as issuing and re-read
 * under that lock, so several instances can run it at once without stepping on each other.
 */
public class ReconcileInvoicesService implements ReconcileInvoicesUseCase {

    private final CredentialPort credentials;
    private final AuthorityAuthenticationPort authentication;
    private final InvoiceRepository invoices;
    private final NumberingLockPort lock;
    private final Reconciler reconciler;
    private final Clock clock;
    private final Duration minAge;
    private final int batchSize;

    /**
     * @param minAge only invoices unchanged for this long are touched, so as not to compete with an
     *     issue in progress
     * @param batchSize maximum invoices per run, to bound the duration of each pass
     */
    public ReconcileInvoicesService(CredentialPort credentials, AuthorityAuthenticationPort authentication,
            AuthorityInvoicingPort wsfe, InvoiceRepository invoices, NumberingLockPort lock,
            Clock clock, Duration minAge, int batchSize) {
        this.credentials = credentials;
        this.authentication = authentication;
        this.invoices = invoices;
        this.lock = lock;
        this.reconciler = new Reconciler(wsfe, invoices);
        this.clock = clock;
        this.minAge = minAge;
        this.batchSize = batchSize;
    }

    @Override
    public Summary reconcilePending() {
        int authorized = 0;
        int released = 0;
        int failed = 0;
        for (InvoiceToReconcile invoice : invoices.findToReconcile(clock.instant().minus(minAge), batchSize)) {
            try {
                InvoiceStatus status = reconcile(invoice).status();
                if (status == InvoiceStatus.AUTHORIZED) {
                    authorized++;
                } else if (status == InvoiceStatus.PENDING) {
                    // The tax authority never got it: issue it again in the background
                    invoices.scheduleRetry(invoice.tenantId(), invoice.invoiceId(),
                            clock.instant().plus(RetrySchedule.delay(0)));
                    released++;
                }
            } catch (RuntimeException e) {
                // The invoice stays as it was and is retried on the next pass. It is not recorded in
                // the history so it does not fill up while the tax authority is down.
                failed++;
            }
        }
        return new Summary(authorized, released, failed);
    }

    private Invoice reconcile(InvoiceToReconcile invoice) {
        DecryptedCredential credential = credentials.getActive(invoice.tenantId(), invoice.environment());
        AccessTicket ticket = authentication.getTicket(credential, AuthorityService.WSFE);
        String key = Reconciler.numberingKey(credential, invoice.pointOfSale(), invoice.type());

        return lock.runWithLock(invoice.tenantId(), key, () -> {
            // Re-read under the lock: an issue or another instance may have resolved it
            Invoice current = invoices.get(invoice.tenantId(), invoice.invoiceId());
            if (current.status() != InvoiceStatus.PROCESSING && current.status() != InvoiceStatus.RECONCILING) {
                return current;
            }
            return reconciler.reconcile(invoice.tenantId(), invoice.invoiceId(), credential, ticket,
                    invoice.pointOfSale(), invoice.type(), current.number(), Reconciler.Fingerprint.of(invoice));
        });
    }
}
