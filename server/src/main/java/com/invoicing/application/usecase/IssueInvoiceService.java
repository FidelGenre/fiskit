package com.invoicing.application.usecase;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.port.in.IssueInvoiceUseCase;
import com.invoicing.application.port.in.IssueResult;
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
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Orquesta la emisión de una factura.
 *
 * <p>Invariante: el número se persiste antes de pedir el CAE. Si la respuesta de la autoridad fiscal se pierde, la
 * factura queda en RECONCILING con su número, y antes de volver a emitir se consulta a la autoridad fiscal. Así
 * un reintento nunca genera un segundo comprobante.
 */
public class IssueInvoiceService implements IssueInvoiceUseCase {

    private final CredentialPort credentials;
    private final AuthorityAuthenticationPort authentication;
    private final AuthorityInvoicingPort wsfe;
    private final InvoiceRepository invoices;
    private final NumberingLockPort lock;
    private final Reconciler reconciler;

    public IssueInvoiceService(
            CredentialPort credentials,
            AuthorityAuthenticationPort authentication,
            AuthorityInvoicingPort wsfe,
            InvoiceRepository invoices,
            NumberingLockPort lock) {
        this.credentials = credentials;
        this.authentication = authentication;
        this.wsfe = wsfe;
        this.invoices = invoices;
        this.lock = lock;
        this.reconciler = new Reconciler(wsfe, invoices);
    }

    @Override
    public IssueResult issue(TenantContext context, IssueInvoiceCommand command) {
        DecryptedCredential credential = credentials.getActive(context.tenantId(), context.environment());
        Invoice invoice = invoices.register(context, credential.id(), command.idempotencyKey(), command.data());
        if (invoice.status().isFinal()) {
            return IssueResult.from(invoice);
        }

        Issue issue = new Issue(context.tenantId(), invoice.id(), credential, command.data());
        AccessTicket ticket = recordingFailure(issue, "loginCms",
                () -> authentication.getTicket(credential, AuthorityService.WSFE));

        Invoice result = lock.runWithLock(
                context.tenantId(), numberingKey(issue), () -> process(issue, ticket));
        return IssueResult.from(result);
    }

    /** Se ejecuta con el bloqueo de numeración tomado. */
    private Invoice process(Issue issue, AccessTicket ticket) {
        // Releer bajo el bloqueo: otra petición con la misma clave pudo haberla terminado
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
            // La autoridad fiscal respondió con un error que garantiza que no autorizó el comprobante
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
     * Resuelve una factura que pudo haberse enviado. Devuelve AUTHORIZED si la autoridad fiscal la tiene, o PENDING
     * sin número si la autoridad fiscal no la registró y se puede volver a emitir.
     */
    private Invoice reconcile(Issue issue, AccessTicket ticket, Invoice current) {
        InvoiceData data = issue.data();
        return recordingFailure(issue, "FECompConsultar", () -> reconciler.reconcile(
                issue.tenantId(), issue.invoiceId(), issue.credential(), ticket,
                data.pointOfSale(), data.type(), current.number(), Reconciler.Fingerprint.of(data)));
    }

    /** Deja constancia en el historial de un fallo al hablar con la autoridad fiscal y lo propaga. */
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
