package com.invoicing.application.port.out;

import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceEvent;
import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceRow;
import com.invoicing.application.port.in.InvoiceBookUseCase.BillingOverview;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.domain.invoice.VoucherKind;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The company's invoices seen one at a time, its billing totals, and its corrections to customers. */
public interface InvoiceBookRepository {

    Optional<InvoiceRow> invoice(UUID tenantId, Environment environment, UUID invoiceId);

    /** The voucher with that type, point of sale and number, for example the invoice a note modifies. */
    Optional<InvoiceRow> voucher(UUID tenantId, Environment environment, VoucherKind type, int pointOfSale,
            long number);

    /** The credit and debit notes that modify the invoice, oldest first. */
    List<InvoiceRow> notesOf(UUID tenantId, Environment environment, UUID invoiceId);

    /** The invoice's history, oldest first. */
    List<InvoiceEvent> events(UUID tenantId, UUID invoiceId);

    /**
     * @param monthStart first day of the current month in Argentina
     * @param today in Argentina, to tell which unpaid invoices are overdue
     */
    BillingOverview billing(UUID tenantId, Environment environment, LocalDate monthStart, LocalDate today);

    /** Saves what the company corrected about a customer; null fields fall back to its latest invoice. */
    void saveCustomer(UUID tenantId, Environment environment, DocumentKind documentType, long documentNumber,
            String name, String email, String address);

    /** The email the company set for the customer, if it corrected it. */
    Optional<String> customerEmail(UUID tenantId, Environment environment, DocumentKind documentType,
            long documentNumber);
}
