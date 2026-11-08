package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.VoucherKind;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface DashboardQueryUseCase {

    /** Métricas del mes en curso, comparadas con el mismo tramo del mes anterior (hora de Argentina). */
    DashboardSummary summary(DashboardSession session, Environment environment);

    /** Eventos más recientes del historial de facturas, del más nuevo al más viejo. */
    List<InvoiceEvent> events(DashboardSession session, Environment environment, int limit);

    /**
     * @param tasaExito autorizadas sobre autorizadas más rechazadas, de 0 a 1; null si no hubo ninguna
     * @param cuotaMensual facturas incluidas en el plan por mes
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
