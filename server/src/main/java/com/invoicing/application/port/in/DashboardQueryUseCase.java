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

    /** The company's invoices in the environment, newest first, filtered and one page at a time. */
    InvoicePage invoices(DashboardSession session, Environment environment, InvoiceFilter filter);

    /**
     * @param query voucher number, point of sale and number ("1-123"), receiver document or CAE; blank for all
     * @param status authorized, rejected or in_progress; null for all
     * @param from voucher date, inclusive; null for no limit
     * @param to voucher date, inclusive; null for no limit
     * @param page from 0
     */
    record InvoiceFilter(String query, String status, LocalDate from, LocalDate to, int page) {
    }

    /** @param hasMore there is another page after this one */
    record InvoicePage(List<InvoiceRow> rows, int page, boolean hasMore) {
    }

    /**
     * @param number null until the tax authority assigns it
     * @param error first reason of a rejection; null otherwise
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
            String error) {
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
