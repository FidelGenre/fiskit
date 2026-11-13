package com.invoicing.application.usecase;

import com.invoicing.application.port.out.DashboardRepository.InvoiceSearch;
import static org.assertj.core.api.Assertions.assertThat;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceEvent;
import com.invoicing.application.port.in.DashboardQueryUseCase.DashboardSummary;
import com.invoicing.application.port.out.DashboardRepository;
import com.invoicing.domain.billing.Plan;
import com.invoicing.domain.billing.Subscription;
import com.invoicing.domain.certificate.Environment;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DashboardQueryServiceTest {

    private static final DashboardSession SESSION = new DashboardSession(UUID.randomUUID(), UUID.randomUUID());

    private final List<Instant[]> ranges = new ArrayList<>();
    private final List<Integer> limits = new ArrayList<>();
    private final DashboardRepository repository = new DashboardRepository() {
        @Override
        public Count count(UUID tenantId, Environment environment, Instant from, Instant until) {
            ranges.add(new Instant[] {from, until});
            return ranges.size() == 1 ? new Count(9, 1, 2) : new Count(3, 3, 0);
        }

        @Override
        public List<com.invoicing.application.port.in.DashboardQueryUseCase.Customer> customers(UUID tenantId,
                Environment environment, String query, int limit) {
            return List.of();
        }

        @Override
        public List<InvoiceEvent> recentEvents(UUID tenantId, Environment environment, int limit) {
            limits.add(limit);
            return List.of();
        }

        @Override
        public List<com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceRow> invoices(UUID tenantId,
                Environment environment, InvoiceSearch search, int offset, int limit) {
            searches.add(search);
            limits.add(offset);
            limits.add(limit);
            return java.util.Collections.nCopies(Math.min(limit, 26), null);
        }
    };
    private final List<InvoiceSearch> searches = new ArrayList<>();

    private final InMemoryQuotas quotas = new InMemoryQuotas();

    @Test
    void comparesTheCurrentMonthWithTheSameSpanOfThePreviousMonthInArgentinaTime() {
        // November 7, 12:00 in Argentina (UTC-3)
        Instant now = Instant.parse("2026-11-07T15:00:00Z");
        quotas.subscription = new Subscription(Plan.PRO, null);
        var service = new DashboardQueryService(repository, Clock.fixed(now, ZoneOffset.UTC), quotas);

        DashboardSummary summary = service.summary(SESSION, Environment.LIVE);

        assertThat(ranges.get(0)).containsExactly(
                Instant.parse("2026-11-01T03:00:00Z"), Instant.parse("2026-12-01T03:00:00Z"));
        assertThat(ranges.get(1)).containsExactly(
                Instant.parse("2026-10-01T03:00:00Z"), Instant.parse("2026-10-07T15:00:00Z"));
        assertThat(summary.authorized()).isEqualTo(9);
        assertThat(summary.authorizedPreviousPeriod()).isEqualTo(3);
        assertThat(summary.successRate()).isEqualTo(0.9);
        assertThat(summary.successRatePreviousPeriod()).isEqualTo(0.5);
        assertThat(summary.inProgress()).isEqualTo(2);
        assertThat(summary.plan()).isEqualTo(Plan.PRO);
        assertThat(summary.monthlyQuota()).isEqualTo(3000);
    }

    @Test
    void previousSpanDoesNotExceedAShorterPreviousMonth() {
        // March 31: February has 28 days
        Instant now = Instant.parse("2026-03-31T20:00:00Z");
        var service = new DashboardQueryService(repository, Clock.fixed(now, ZoneOffset.UTC), quotas);

        service.summary(SESSION, Environment.TEST);

        assertThat(ranges.get(1)[1]).isEqualTo(Instant.parse("2026-03-01T03:00:00Z"));
    }

    @Test
    void withoutFinishedInvoicesTheSuccessRateIsNull() {
        DashboardRepository empty = new DashboardRepository() {
            @Override
            public Count count(UUID tenantId, Environment environment, Instant from, Instant until) {
                return new Count(0, 0, 4);
            }

            @Override
            public List<InvoiceEvent> recentEvents(UUID tenantId, Environment environment, int limit) {
                return List.of();
            }

            @Override
            public List<com.invoicing.application.port.in.DashboardQueryUseCase.Customer> customers(UUID tenantId,
                    Environment environment, String query, int limit) {
                return List.of();
            }

            @Override
            public List<com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceRow> invoices(UUID tenantId,
                    Environment environment, InvoiceSearch search, int offset, int limit) {
                return List.of();
            }
        };

        assertThat(new DashboardQueryService(empty, Clock.systemUTC(), quotas).summary(SESSION, Environment.LIVE).successRate())
                .isNull();
    }

    @Test
    void capsTheEventLimit() {
        var service = new DashboardQueryService(repository, Clock.systemUTC(), quotas);

        service.events(SESSION, Environment.LIVE, 10_000);
        service.events(SESSION, Environment.LIVE, 0);

        assertThat(limits).containsExactly(200, 1);
    }

    @Test
    void theInvoiceSearchUnderstandsNumbersDocumentsCaesAndStatuses() {
        var pointAndNumber = DashboardQueryService.search(filter("0001-00000123", null));
        assertThat(pointAndNumber.pointOfSale()).isEqualTo(1);
        assertThat(pointAndNumber.number()).isEqualTo(123L);

        assertThat(DashboardQueryService.search(filter("20-11111111-2", null)).number()).isEqualTo(20111111112L);
        assertThat(DashboardQueryService.search(filter("30.123.456", null)).number()).isEqualTo(30123456L);
        assertThat(DashboardQueryService.search(filter("76451234567890", null)).cae()).isEqualTo("76451234567890");
        assertThat(DashboardQueryService.search(filter("abc", null)).number()).isEqualTo(-1L);
        assertThat(DashboardQueryService.search(filter("", "rejected")).statuses()).containsExactly("REJECTED", "FAILED");
        assertThat(DashboardQueryService.search(filter(null, "anything")).statuses()).isNull();
    }

    @Test
    void invoicesComeInPagesAndSayWhetherThereIsAnother() {
        var service = new DashboardQueryService(repository, Clock.systemUTC(), quotas);

        var page = service.invoices(SESSION, Environment.TEST, new com.invoicing.application.port.in.DashboardQueryUseCase
                .InvoiceFilter(null, null, null, null, 2));

        assertThat(limits).containsExactly(50, 26);
        assertThat(page.rows()).hasSize(25);
        assertThat(page.hasMore()).isTrue();
        assertThat(page.page()).isEqualTo(2);
    }

    private static com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceFilter filter(String query, String status) {
        return new com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceFilter(query, status, null, null, 0);
    }
}
