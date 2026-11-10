package com.invoicing.application.usecase;

import com.invoicing.application.command.TenantContext;
import java.util.UUID;

/** Told when an invoice has just been authorized; must never fail the issue. */
@FunctionalInterface
public interface AuthorizedInvoiceListener {

    AuthorizedInvoiceListener NONE = (context, invoiceId) -> {
    };

    void authorized(TenantContext context, UUID invoiceId);
}
