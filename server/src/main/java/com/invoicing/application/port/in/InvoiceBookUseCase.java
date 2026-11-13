package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceEvent;
import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceRow;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.PrintDetails;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** The dashboard's view of one invoice, the month's billing at a glance, and corrections to customers. */
public interface InvoiceBookUseCase {

    /**
     * Everything about one voucher: its tax data, what is printed, its history, the notes on it and, for a
     * note, the invoice it modifies.
     *
     * @throws InvoiceNotFoundException if it does not exist in the environment
     */
    InvoiceDetail detail(DashboardSession session, Environment environment, java.util.UUID invoiceId);

    /** What was invoiced this month in Argentina, and what customers still owe. */
    BillingOverview billing(DashboardSession session, Environment environment);

    /**
     * Corrects a customer's name, email or address; blank fields go back to the ones on its latest invoice.
     *
     * @throws InvalidDataException if the email is not valid or a field is too long
     */
    void updateCustomer(DashboardSession session, Environment environment, DocumentKind documentType,
            long documentNumber, String name, String email, String address);

    /**
     * @param data null if the stored request cannot be read
     * @param details null if it has nothing printed beyond the tax data
     * @param original for a note, the invoice it modifies; null otherwise or if it is not found
     */
    record InvoiceDetail(InvoiceRow row, InvoiceData data, PrintDetails details, List<InvoiceEvent> events,
            List<InvoiceRow> notes, InvoiceRow original) {
    }

    /**
     * @param monthAmount invoices and debit notes less credit notes dated this month
     * @param unpaidAmount what is still owed on the invoices followed for payment
     */
    record BillingOverview(LocalDate monthStart, BigDecimal monthAmount, long monthInvoices, long unpaid,
            BigDecimal unpaidAmount, long overdue, BigDecimal overdueAmount, long customers) {
    }
}
