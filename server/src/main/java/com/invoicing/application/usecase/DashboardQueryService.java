package com.invoicing.application.usecase;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.DashboardQueryUseCase;
import com.invoicing.application.port.out.DashboardRepository;
import com.invoicing.application.port.out.DashboardRepository.Count;
import com.invoicing.domain.certificate.Environment;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

public class DashboardQueryService implements DashboardQueryUseCase {

    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final int MAX_LIMIT = 200;

    private final DashboardRepository dashboard;
    private final Clock clock;
    private final long monthlyQuota;

    public DashboardQueryService(DashboardRepository dashboard, Clock clock, long monthlyQuota) {
        this.dashboard = dashboard;
        this.clock = clock;
        this.monthlyQuota = monthlyQuota;
    }

    @Override
    public DashboardSummary summary(DashboardSession session, Environment environment) {
        Instant now = clock.instant();
        ZonedDateTime monthStart = now.atZone(ARGENTINA).withDayOfMonth(1).toLocalDate().atStartOfDay(ARGENTINA);
        ZonedDateTime previousMonthStart = monthStart.minusMonths(1);
        // Mismo tramo transcurrido, para no comparar 7 días contra un mes entero
        Instant previousSpanEnd = min(
                previousMonthStart.toInstant().plus(Duration.between(monthStart.toInstant(), now)),
                monthStart.toInstant());

        // El mes en curso va hasta el inicio del siguiente y no hasta "ahora": los relojes de la
        // aplicación y de la base nunca coinciden del todo, y una factura recién creada podría quedar afuera
        Count current = dashboard.count(session.tenantId(), environment, monthStart.toInstant(), monthStart.plusMonths(1).toInstant());
        Count previous = dashboard.count(session.tenantId(), environment, previousMonthStart.toInstant(), previousSpanEnd);
        return new DashboardSummary(environment, monthStart.toInstant(), current.authorized(), previous.authorized(),
                current.rejected(), current.inProgress(), successRate(current), successRate(previous), monthlyQuota);
    }

    @Override
    public List<InvoiceEvent> events(DashboardSession session, Environment environment, int limit) {
        return dashboard.recentEvents(session.tenantId(), environment, Math.clamp(limit, 1, MAX_LIMIT));
    }

    private static Double successRate(Count count) {
        long finished = count.authorized() + count.rejected();
        return finished == 0 ? null : (double) count.authorized() / finished;
    }

    private static Instant min(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }
}
