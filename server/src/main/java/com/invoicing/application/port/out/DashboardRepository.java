package com.invoicing.application.port.out;

import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceEvent;
import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Consultas de solo lectura para el dashboard. */
public interface DashboardRepository {

    /** Facturas creadas en [desde, hasta), agrupadas por resultado. */
    Count count(UUID tenantId, Environment environment, Instant from, Instant until);

    List<InvoiceEvent> recentEvents(UUID tenantId, Environment environment, int limit);

    record Count(long authorized, long rejected, long inProgress) {
    }
}
