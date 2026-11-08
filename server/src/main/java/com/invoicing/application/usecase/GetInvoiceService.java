package com.invoicing.application.usecase;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.GetInvoiceUseCase;
import com.invoicing.application.port.in.InvoiceNotFoundException;
import com.invoicing.application.port.in.IssueResult;
import com.invoicing.application.port.out.InvoiceRepository;
import java.util.UUID;

public class GetInvoiceService implements GetInvoiceUseCase {

    private final InvoiceRepository invoices;

    public GetInvoiceService(InvoiceRepository invoices) {
        this.invoices = invoices;
    }

    @Override
    public IssueResult get(TenantContext context, UUID invoiceId) {
        return invoices.find(context, invoiceId)
                .map(IssueResult::from)
                .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
    }
}
