package com.invoicing.application.usecase;

import com.invoicing.application.command.TenantContext;
import java.util.UUID;

/** Told when an invoice reaches a final status; must never fail the issue. */
@FunctionalInterface
public interface AuthorizedInvoiceListener {

    AuthorizedInvoiceListener NONE = (context, invoiceId) -> {
    };

    void authorized(TenantContext context, UUID invoiceId);

    /** The invoice was rejected by the tax authority or the background retries gave up. */
    default void failed(TenantContext context, UUID invoiceId) {
    }
}
