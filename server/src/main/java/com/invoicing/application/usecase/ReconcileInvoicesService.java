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
 * Reconciliación en segundo plano. Sin esto, una factura con resultado incierto solo se resolvía si
 * el cliente reintentaba con la misma clave de idempotencia.
 *
 * <p>Concurrencia: cada factura se procesa con el mismo bloqueo de numeración que la emisión y se
 * relee bajo ese bloqueo, así que varias instancias pueden correrlo a la vez sin pisarse.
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
     * @param antiguedadMinima solo se tocan facturas sin cambios desde hace este tiempo, para no
     *     competir con una emisión en curso
     * @param tamanioLote máximo de facturas por ejecución, para acotar el tiempo de cada pasada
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
                    released++;
                }
            } catch (RuntimeException e) {
                // La factura queda como estaba y se reintenta en la próxima pasada. No se registra en
                // el historial para no llenarlo mientras la autoridad fiscal esté caída.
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
            // Releer bajo el bloqueo: una emisión o otra instancia pudo haberla resuelto
            Invoice current = invoices.get(invoice.tenantId(), invoice.invoiceId());
            if (current.status() != InvoiceStatus.PROCESSING && current.status() != InvoiceStatus.RECONCILING) {
                return current;
            }
            return reconciler.reconcile(invoice.tenantId(), invoice.invoiceId(), credential, ticket,
                    invoice.pointOfSale(), invoice.type(), current.number(), Reconciler.Fingerprint.of(invoice));
        });
    }
}
