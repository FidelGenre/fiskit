package com.invoicing.application.port.in;

import com.invoicing.application.command.TenantContext;
import java.util.UUID;

public interface GetInvoiceUseCase {

    /**
     * Current state of a tenant invoice in the request's environment. Read only: an invoice in
     * RECONCILING is resolved by repeating the POST with the same idempotency key.
     *
     * @throws InvoiceNotFoundException if it does not exist for that tenant and environment
     */
    IssueResult get(TenantContext context, UUID invoiceId);
}
