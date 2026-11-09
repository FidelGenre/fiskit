package com.invoicing.application.port.in;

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
