package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.invoicing.application.port.in.PlatformAdminUseCase.ExpiringCertificate;
import com.invoicing.application.port.in.PlatformAdminUseCase.PlatformHealth;
import com.invoicing.application.port.out.EmailOutboxPort.Email;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlatformMonitorServiceTest {

    private final TestAccounts.InMemoryPlatform platform = new TestAccounts.InMemoryPlatform();
    private final List<Email> sent = new ArrayList<>();
    private final MovableClock clock = new MovableClock(Instant.parse("2026-11-11T12:00:00Z"));
    private final PlatformMonitorService monitor = new PlatformMonitorService(platform, sent::add,
            new EmailTemplates("FisKit", "https://fiskit.test"), clock, "admin@fiskit.test");

    @Test
    void manyRejectionsAlertOnceEveryTwoHours() {
        platform.health = new PlatformHealth(10, 4, 2, 0, 0, 0, BigDecimal.ZERO);

        assertThat(monitor.checkAlerts()).containsExactly("rejections");
        assertThat(monitor.checkAlerts()).isEmpty();
        clock.now = clock.now.plus(Duration.ofHours(2));
        assertThat(monitor.checkAlerts()).containsExactly("rejections");

        assertThat(sent).hasSize(2).first().satisfies(email -> {
            assertThat(email.recipient()).isEqualTo("admin@fiskit.test");
            assertThat(email.subject()).contains("Muchas facturas rechazadas");
            assertThat(email.text()).contains("6 facturas reales rechazadas o fallidas");
        });
    }

    @Test
    void invoicesWaitingForRetriesMeanTheAuthorityIsDown() {
        platform.health = new PlatformHealth(0, 0, 0, 3, 0, 0, BigDecimal.ZERO);

        assertThat(monitor.checkAlerts()).containsExactly("authority-down");
    }

    @Test
    void aQuietPlatformSendsNoAlerts() {
        platform.health = new PlatformHealth(40, 1, 0, 1, 0, 0, BigDecimal.ZERO);

        assertThat(monitor.checkAlerts()).isEmpty();
        assertThat(sent).isEmpty();
    }

    @Test
    void theDailySummaryHasYesterdaysFiguresAndTheCertificatesToRenew() {
        platform.health = new PlatformHealth(120, 3, 1, 0, 2, 4, new BigDecimal("52000"));
        platform.expiring = List.of(new ExpiringCertificate("ACME SA", "LIVE", Instant.parse("2026-11-30T12:00:00Z")));

        monitor.sendDailySummary();

        assertThat(sent).singleElement().satisfies(email -> {
            assertThat(email.subject()).isEqualTo("Resumen de FisKit del 10/11/2026");
            assertThat(email.text()).contains("120 facturas reales autorizadas", "4 rechazadas o fallidas",
                    "2 empresas nuevas", "4 cobros por $ 52000", "Certificado de ACME SA (producción) vence el 30/11/2026");
        });
    }

    @Test
    void withoutAnAdminEmailNothingIsSent() {
        PlatformMonitorService silent = new PlatformMonitorService(platform, sent::add,
                new EmailTemplates("FisKit", "https://fiskit.test"), clock, "");
        platform.health = new PlatformHealth(0, 10, 0, 10, 0, 0, BigDecimal.ZERO);

        assertThat(silent.checkAlerts()).isEmpty();
        silent.sendDailySummary();
        assertThat(sent).isEmpty();
    }

    private static final class MovableClock extends Clock {
        Instant now;

        MovableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
