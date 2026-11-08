package com.invoicing.application.port.in;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.command.IssueInvoiceCommand;

public interface IssueInvoiceUseCase {

    /**
     * Issues the invoice at the tax authority and persists the result.
     *
     * <p>A tax authority rejection is a result, not an exception: it comes back with status REJECTED and
     * the authority's errors. If it is unknown whether the authority authorized it, it comes back with
     * status RECONCILING; repeating the request with the same idempotency key resolves it.
     *
     * @throws com.invoicing.domain.invoice.InvalidInvoiceException if the data is not valid
     * @throws com.invoicing.application.port.out.IdempotencyConflictException if the key was already used with other
     *     data
     * @throws com.invoicing.application.port.out.AuthorityAuthenticationException if no WSAA ticket could be obtained
     * @throws com.invoicing.application.port.out.AuthorityInvoicingException if the tax authority failed before
     *     receiving
     *     the invoice; nothing was issued and it can be retried with the same key
     */
    IssueResult issue(TenantContext context, IssueInvoiceCommand command);
}
