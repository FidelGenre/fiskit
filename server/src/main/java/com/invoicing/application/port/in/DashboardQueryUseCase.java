package com.invoicing.application.port.in;

import com.invoicing.domain.invoice.DocumentKind;
import java.time.LocalDate;
import java.math.BigDecimal;
import com.invoicing.application.command.DashboardSession;
import com.invoicing.domain.billing.Plan;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.VoucherKind;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface DashboardQueryUseCase {

    /** Current month metrics, compared with the same span of the previous month (Argentina time). */
    DashboardSummary summary(DashboardSession session, Environment environment);

    /** Most recent events from the invoice history, newest first. */
    List<InvoiceEvent> events(DashboardSession session, Environment environment, int limit);

    /**
     * The company's customers: everyone it issued an authorized invoice to with a CUIT, CUIL or DNI, with the
     * latest name, email and address it used, most recent first.
     *
     * @param query part of the name or of the document number; blank for all
     */
    List<Customer> customers(DashboardSession session, Environment environment, String query, int limit);

    /**
     * @param vatConditionId the receiver VAT condition of the latest invoice
     * @param unpaid invoices followed for payment and not paid yet
     */
    record Customer(DocumentKind documentType, long documentNumber, int vatConditionId, String name, String email,
            String address, long invoices, BigDecimal invoiced, long unpaid, BigDecimal unpaidAmount,
            Instant lastInvoiceAt) {
    }

    /** The company's invoices in the environment, newest first, filtered and one page at a time. */
    InvoicePage invoices(DashboardSession session, Environment environment, InvoiceFilter filter);

    /**
     * @param query voucher number, point of sale and number ("1-123"), receiver document or CAE; blank for all
     * @param status authorized, rejected or in_progress; null for all
     * @param from voucher date, inclusive; null for no limit
     * @param to voucher date, inclusive; null for no limit
     * @param page from 0
     * @param collection unpaid, overdue or paid: only the invoices followed for payment; null for all
     */
    record InvoiceFilter(String query, String status, LocalDate from, LocalDate to, int page, String collection) {

        public InvoiceFilter(String query, String status, LocalDate from, LocalDate to, int page) {
            this(query, status, from, to, page, null);
        }
    }

    /** @param hasMore there is another page after this one */
    record InvoicePage(List<InvoiceRow> rows, int page, boolean hasMore) {
    }

    /**
     * @param number null until the tax authority assigns it
     * @param error first reason of a rejection; null otherwise
     * @param receiverName as written when it was issued; null if none
     * @param receiverEmail the customer email it was issued with; null if none
     * @param collection null if the invoice is not followed for payment
     * @param cancelled authorized credit notes cover the whole invoice
     * @param credited total of the authorized credit notes on this invoice; zero for notes
     * @param debited total of the authorized debit notes on this invoice; zero for notes
     */
    record InvoiceRow(
            UUID id,
            Instant createdAt,
            LocalDate date,
            int pointOfSale,
            VoucherKind voucherType,
            Long number,
            String status,
            DocumentKind receiverDocumentType,
            long receiverDocumentNumber,
            BigDecimal total,
            String currency,
            String cae,
            LocalDate caeDueDate,
            String error,
            String receiverName,
            String receiverEmail,
            Collection collection,
            boolean cancelled,
            BigDecimal credited,
            BigDecimal debited) {

        /** What the customer still owes on it: the total, less credit notes, plus debit notes. */
        public BigDecimal owed() {
            return total.subtract(credited).add(debited);
        }

        public InvoiceRow(UUID id, Instant createdAt, LocalDate date, int pointOfSale, VoucherKind voucherType,
                Long number, String status, DocumentKind receiverDocumentType, long receiverDocumentNumber,
                BigDecimal total, String currency, String cae, LocalDate caeDueDate, String error) {
            this(id, createdAt, date, pointOfSale, voucherType, number, status, receiverDocumentType,
                    receiverDocumentNumber, total, currency, cae, caeDueDate, error, null, null, null, false,
                    BigDecimal.ZERO, BigDecimal.ZERO);
        }
    }

    /** An invoice the company collects later. @param dueDate null if it has no date */
    record Collection(LocalDate dueDate, boolean autoRemind, Instant paidAt, int remindersSent,
            Instant lastReminderAt) {
    }

    /**
     * @param successRate authorized over authorized plus rejected, from 0 to 1; null if there were none
     * @param plan the company's subscription plan
     * @param monthlyQuota live invoices included in the plan per month and CUIT
     */
    record DashboardSummary(
            Environment environment,
            Instant periodStart,
            long authorized,
            long authorizedPreviousPeriod,
            long rejected,
            long inProgress,
            Double successRate,
            Double successRatePreviousPeriod,
            Plan plan,
            long monthlyQuota) {
    }

    record InvoiceEvent(
            long id,
            UUID invoiceId,
            Instant occurredAt,
            String type,
            String previousStatus,
            String newStatus,
            String authorityOperation,
            String errorCode,
            String message,
            int pointOfSale,
            VoucherKind voucherType,
            Long number) {
    }
}
