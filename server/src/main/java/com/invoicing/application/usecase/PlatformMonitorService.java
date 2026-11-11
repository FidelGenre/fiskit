package com.invoicing.application.usecase;

import com.invoicing.application.port.in.PlatformAdminUseCase.ExpiringCertificate;
import com.invoicing.application.port.in.PlatformAdminUseCase.PlatformHealth;
import com.invoicing.application.port.out.EmailOutboxPort;
import com.invoicing.application.port.out.PlatformRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Watches the platform for its owner: emails an alert when something needs attention now (many
 * rejections, the tax authority down) and a daily summary. Only figures and states: never the content of
 * a company's invoices.
 */
public class PlatformMonitorService {

    /** Window the alerts look at, and how often the same alert may repeat. */
    static final Duration WINDOW = Duration.ofMinutes(15);
    static final Duration REPEAT_AFTER = Duration.ofHours(2);
    static final int REJECTIONS_ALERT = 5;
    static final int RETRYING_ALERT = 3;
    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");

    private final PlatformRepository platform;
    private final EmailOutboxPort outbox;
    private final EmailTemplates templates;
    private final Clock clock;
    private final String adminEmail;
    private final Map<String, Instant> lastAlert = new ConcurrentHashMap<>();

    /** @param adminEmail where alerts and summaries go; blank turns them off */
    public PlatformMonitorService(PlatformRepository platform, EmailOutboxPort outbox, EmailTemplates templates,
            Clock clock, String adminEmail) {
        this.platform = platform;
        this.outbox = outbox;
        this.templates = templates;
        this.clock = clock;
        this.adminEmail = adminEmail == null ? "" : adminEmail.strip();
    }

    /** @return the alerts sent */
    public List<String> checkAlerts() {
        List<String> sent = new ArrayList<>();
        if (adminEmail.isEmpty()) {
            return sent;
        }
        Instant now = clock.instant();
        PlatformHealth health = platform.health(now.minus(WINDOW));
        long problems = health.rejected() + health.failed();
        if (problems >= REJECTIONS_ALERT) {
            alert("rejections", now, "Muchas facturas rechazadas", List.of(
                    problems + " facturas reales rechazadas o fallidas en los últimos 15 minutos ("
                            + health.authorized() + " autorizadas).",
                    "Puede ser un cambio de ARCA, un cliente con datos mal cargados o un error nuestro."), sent);
        }
        if (health.retrying() >= RETRYING_ALERT) {
            alert("authority-down", now, "ARCA parece caída", List.of(
                    health.retrying() + " facturas reales esperando reintento en los últimos 15 minutos.",
                    "FisKit las sigue reintentando solo durante 24 horas; no hace falta hacer nada salvo vigilar."),
                    sent);
        }
        return sent;
    }

    /** Yesterday in Argentina: invoices, failures, new companies, payments and certificates to renew. */
    public void sendDailySummary() {
        if (adminEmail.isEmpty()) {
            return;
        }
        LocalDate today = LocalDate.now(clock.withZone(ARGENTINA));
        Instant since = today.minusDays(1).atStartOfDay(ARGENTINA).toInstant();
        PlatformHealth health = platform.health(since);
        List<ExpiringCertificate> expiring = platform.expiringCertificates(clock.instant().plus(Duration.ofDays(30)));
        outbox.enqueue(templates.dailySummary(adminEmail, today.minusDays(1), health, expiring));
    }

    private void alert(String kind, Instant now, String title, List<String> lines, List<String> sent) {
        Instant previous = lastAlert.get(kind);
        if (previous != null && now.isBefore(previous.plus(REPEAT_AFTER))) {
            return;
        }
        lastAlert.put(kind, now);
        outbox.enqueue(templates.platformAlert(adminEmail, title, lines));
        sent.add(kind);
    }
}
