package com.invoicing.application.usecase;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.port.in.IssueInvoiceUseCase;
import com.invoicing.application.port.in.IssueResult;
import com.invoicing.application.port.in.QuotaExceededException;
import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.application.port.out.NumberingLockPort;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.AuthorityInvoicingException;
import com.invoicing.application.port.out.AuthorityInvoicingPort;
import com.invoicing.application.port.out.AuthorityInvoicingPort.CaeResponse;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AuthorityService;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.application.port.in.RetryInvoicesUseCase;
import com.invoicing.application.port.out.InvoiceRepository.DueRetry;
import com.invoicing.application.port.out.InvoiceRepository.StoredInvoice;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * Orchestrates issuing an invoice.
 *
 * <p>Invariant: the number is persisted before requesting the CAE. If the tax authority's response is
 * lost, the invoice stays in RECONCILING with its number, and the tax authority is queried before
 * issuing again. A retry therefore never creates a second voucher.
 */
public class IssueInvoiceService implements IssueInvoiceUseCase, RetryInvoicesUseCase {

    private static final int RETRY_BATCH = 50;

    private final Clock clock;
    private final AuthorizedInvoiceListener listener;
    private final CredentialPort credentials;
    private final AuthorityAuthenticationPort authentication;
    private final AuthorityInvoicingPort wsfe;
    private final InvoiceRepository invoices;
    private final NumberingLockPort lock;
    private final Reconciler reconciler;
    private final InvoiceQuota quota;

    public IssueInvoiceService(
            CredentialPort credentials,
            AuthorityAuthenticationPort authentication,
            AuthorityInvoicingPort wsfe,
            InvoiceRepository invoices,
            NumberingLockPort lock,
            InvoiceQuota quota,
            Clock clock) {
        this(credentials, authentication, wsfe, invoices, lock, quota, clock, AuthorizedInvoiceListener.NONE);
    }

    /** @param listener told after each authorization, for example to email the voucher to the customer */
    public IssueInvoiceService(
            CredentialPort credentials,
            AuthorityAuthenticationPort authentication,
            AuthorityInvoicingPort wsfe,
            InvoiceRepository invoices,
            NumberingLockPort lock,
            InvoiceQuota quota,
            Clock clock,
            AuthorizedInvoiceListener listener) {
        this.listener = listener;
        this.clock = clock;
        this.credentials = credentials;
        this.authentication = authentication;
        this.wsfe = wsfe;
        this.invoices = invoices;
        this.lock = lock;
        this.reconciler = new Reconciler(wsfe, invoices);
        this.quota = quota;
    }

    @Override
    public IssueResult issue(TenantContext context, IssueInvoiceCommand command) {
        DecryptedCredential credential = credentials.getActive(context.tenantId(), context.environment());
        try {
            quota.checkCanIssue(context, credential.id());
        } catch (QuotaExceededException e) {
            // A retry of an invoice that already finished still gets its result
            Optional<Invoice> previous = command.idempotencyKey() == null ? Optional.empty()
                    : invoices.findByIdempotencyKey(context, command.idempotencyKey());
            if (previous.isPresent() && previous.get().status().isFinal()) {
                return IssueResult.from(previous.get());
            }
            throw e;
        }
        Invoice invoice = invoices.register(context, credential.id(), command.idempotencyKey(), command.data());
        if (command.details() != null) {
            invoices.saveDetails(context.tenantId(), invoice.id(), command.details());
        }
        if (invoice.status().isFinal()) {
            return IssueResult.from(invoice);
        }

        try {
            return IssueResult.from(send(context, credential, invoice.id(), command.data()));
        } catch (AuthorityAuthenticationException | AuthorityInvoicingException e) {
            // The tax authority is down: with an idempotency key the invoice stays PENDING and is issued
            // in the background (202). Without one, the client retries on its own, so it gets the error.
            if (command.idempotencyKey() == null || !retryable(e)) {
                throw e;
            }
            invoices.scheduleRetry(context.tenantId(), invoice.id(), clock.instant().plus(RetrySchedule.delay(0)));
            return IssueResult.from(invoices.get(context.tenantId(), invoice.id()));
        }
    }

    @Override
    public Summary retryDue() {
        int authorized = 0;
        int rejected = 0;
        int rescheduled = 0;
        int failed = 0;
        Instant now = clock.instant();
        for (DueRetry due : invoices.findDueRetries(now, RETRY_BATCH)) {
            TenantContext context = new TenantContext(due.tenantId(), due.environment());
            Optional<StoredInvoice> stored = invoices.findStored(context, due.invoiceId());
            if (stored.isEmpty() || stored.get().invoice().status() != InvoiceStatus.PENDING) {
                continue;
            }
            try {
                DecryptedCredential credential = credentials.getActive(context.tenantId(), context.environment());
                InvoiceStatus status = send(context, credential, due.invoiceId(), stored.get().data()).status();
                if (status == InvoiceStatus.AUTHORIZED) {
                    authorized++;
                } else if (status == InvoiceStatus.REJECTED) {
                    rejected++;
                }
            } catch (RuntimeException e) {
                try {
                    if (retryable(e) && !RetrySchedule.exhausted(due.createdAt(), now)) {
                        invoices.scheduleRetry(due.tenantId(), due.invoiceId(),
                                now.plus(RetrySchedule.delay(due.attempts())));
                        rescheduled++;
                    } else {
                        invoices.markFailed(due.tenantId(), due.invoiceId(), e.getMessage());
                        listener.failed(context, due.invoiceId());
                        failed++;
                    }
                } catch (RuntimeException raced) {
                    // A client retry changed it meanwhile; the next pass sees its new status
                }
            }
        }
        return new Summary(authorized, rejected, rescheduled, failed);
    }

    /** Gets the ticket and sends the invoice under the numbering lock. */
    private Invoice send(TenantContext context, DecryptedCredential credential, UUID invoiceId, InvoiceData data) {
        Issue issue = new Issue(context.tenantId(), invoiceId, credential, data);
        AccessTicket ticket = recordingFailure(issue, "loginCms",
                () -> authentication.getTicket(credential, AuthorityService.WSFE));

        // Only the request that decides the invoice tells the listener: the others that waited on the lock
        // with the same key (a store notifying the same order three times) would email it again
        AtomicBoolean decidedHere = new AtomicBoolean();
        Invoice result = lock.runWithLock(context.tenantId(), numberingKey(issue), () -> {
            Invoice current = invoices.get(issue.tenantId(), issue.invoiceId());
            if (current.status().isFinal()) {
                return current;
            }
            decidedHere.set(true);
            return process(issue, ticket);
        });
        if (!decidedHere.get()) {
            return result;
        }
        if (result.status() == InvoiceStatus.AUTHORIZED) {
            quota.afterIssue(context, credential.id());
            listener.authorized(context, invoiceId);
        } else if (result.status() == InvoiceStatus.REJECTED) {
            listener.failed(context, invoiceId);
        }
        return result;
    }

    private static boolean retryable(RuntimeException e) {
        if (e instanceof AuthorityAuthenticationException authentication) {
            return authentication.retryable();
        }
        if (e instanceof AuthorityInvoicingException invoicing) {
            return invoicing.reason().retryable();
        }
        return false;
    }

    /** Runs with the numbering lock held. */
    private Invoice process(Issue issue, AccessTicket ticket) {
        // Re-read under the lock: another request with the same key may have finished it
        Invoice current = invoices.get(issue.tenantId(), issue.invoiceId());
        if (current.status().isFinal()) {
            return current;
        }
        if (current.status() == InvoiceStatus.PROCESSING || current.status() == InvoiceStatus.RECONCILING) {
            Invoice reconciled = reconcile(issue, ticket, current);
            if (reconciled.status().isFinal()) {
                return reconciled;
            }
        }

        InvoiceData data = issue.data();
        long number = recordingFailure(issue, "FECompUltimoAutorizado",
                () -> wsfe.lastAuthorized(ticket, issue.credential(), data.pointOfSale(), data.type())) + 1;
        invoices.assignNumber(issue.tenantId(), issue.invoiceId(), number);

        CaeResponse response;
        try {
            response = wsfe.requestCae(ticket, issue.credential(), data, number);
        } catch (AuthorityInvoicingException e) {
            if (e.reason() == AuthorityInvoicingException.Reason.UNCERTAIN_RESULT) {
                return invoices.markForReconciliation(issue.tenantId(), issue.invoiceId(), e.getMessage());
            }
            // The tax authority responded with an error that guarantees it did not authorize the voucher
            invoices.releaseNumber(issue.tenantId(), issue.invoiceId(), describe(e));
            throw e;
        }

        if (response.approved()) {
            return invoices.registerAuthorization(issue.tenantId(), issue.invoiceId(), number,
                    response.cae(), response.caeDueDate(), response.observations());
        }
        return invoices.registerRejection(
                issue.tenantId(), issue.invoiceId(), response.errors(), response.observations());
    }

    /**
     * Resolves an invoice that may have been sent. Returns AUTHORIZED if the tax authority has it, or
     * PENDING without a number if the tax authority did not record it and it can be issued again.
     */
    private Invoice reconcile(Issue issue, AccessTicket ticket, Invoice current) {
        InvoiceData data = issue.data();
        return recordingFailure(issue, "FECompConsultar", () -> reconciler.reconcile(
                issue.tenantId(), issue.invoiceId(), issue.credential(), ticket,
                data.pointOfSale(), data.type(), current.number(), Reconciler.Fingerprint.of(data)));
    }

    /** Records in the history a failure talking to the tax authority and rethrows it. */
    private <T> T recordingFailure(Issue issue, String operation, Supplier<T> call) {
        try {
            return call.get();
        } catch (AuthorityAuthenticationException e) {
            invoices.registerFailure(issue.tenantId(), issue.invoiceId(), operation, e.authorityCode(), e.getMessage());
            throw e;
        } catch (AuthorityInvoicingException e) {
            invoices.registerFailure(issue.tenantId(), issue.invoiceId(), operation, e.reason().name(), describe(e));
            throw e;
        }
    }

    private static String describe(AuthorityInvoicingException e) {
        return e.errors().isEmpty() ? e.getMessage() : e.getMessage() + " " + e.errors();
    }

    private static String numberingKey(Issue issue) {
        return Reconciler.numberingKey(issue.credential(), issue.data().pointOfSale(), issue.data().type());
    }

    private record Issue(UUID tenantId, UUID invoiceId, DecryptedCredential credential, InvoiceData data) {
    }
}
