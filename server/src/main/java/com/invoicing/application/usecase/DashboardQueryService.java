package com.invoicing.application.usecase;

import com.invoicing.application.port.out.DashboardRepository.InvoiceSearch;
import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.DashboardQueryUseCase;
import com.invoicing.application.port.out.DashboardRepository;
import com.invoicing.application.port.out.DashboardRepository.Count;
import com.invoicing.application.port.out.QuotaRepository;
import com.invoicing.domain.billing.Subscription;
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
    private final QuotaRepository quotas;

    public DashboardQueryService(DashboardRepository dashboard, Clock clock, QuotaRepository quotas) {
        this.dashboard = dashboard;
        this.clock = clock;
        this.quotas = quotas;
    }

    @Override
    public DashboardSummary summary(DashboardSession session, Environment environment) {
        Instant now = clock.instant();
        ZonedDateTime monthStart = now.atZone(ARGENTINA).withDayOfMonth(1).toLocalDate().atStartOfDay(ARGENTINA);
        ZonedDateTime previousMonthStart = monthStart.minusMonths(1);
        // Same elapsed span, so 7 days are not compared with a whole month
        Instant previousSpanEnd = min(
                previousMonthStart.toInstant().plus(Duration.between(monthStart.toInstant(), now)),
                monthStart.toInstant());

        // The current month runs until the start of the next one, not until "now": the application
        // and database clocks never match exactly, and a just-created invoice could be left out
        Count current = dashboard.count(session.tenantId(), environment, monthStart.toInstant(), monthStart.plusMonths(1).toInstant());
        Count previous = dashboard.count(session.tenantId(), environment, previousMonthStart.toInstant(), previousSpanEnd);
        Subscription subscription = quotas.subscription(session.tenantId());
        return new DashboardSummary(environment, monthStart.toInstant(), current.authorized(), previous.authorized(),
                current.rejected(), current.inProgress(), successRate(current), successRate(previous), subscription.plan(), subscription.monthlyQuota());
    }

    @Override
    public List<InvoiceEvent> events(DashboardSession session, Environment environment, int limit) {
        return dashboard.recentEvents(session.tenantId(), environment, Math.clamp(limit, 1, MAX_LIMIT));
    }

    @Override
    public List<Customer> customers(DashboardSession session, Environment environment, String query, int limit) {
        String clean = query == null ? "" : query.strip().toLowerCase(java.util.Locale.ROOT);
        // A CUIT may come with dashes or dots: search its digits
        String digits = clean.replaceAll("[-. ]", "");
        if (!digits.isEmpty() && digits.chars().allMatch(Character::isDigit)) {
            clean = digits;
        }
        return dashboard.customers(session.tenantId(), environment, clean.isEmpty() ? null : clean,
                Math.clamp(limit, 1, MAX_LIMIT));
    }

    /** Rows per page of the invoice list. */
    static final int PAGE_SIZE = 25;
    private static final java.util.regex.Pattern POINT_AND_NUMBER = java.util.regex.Pattern.compile("^(\\d{1,5})-(\\d{1,8})$");

    @Override
    public InvoicePage invoices(DashboardSession session, Environment environment, InvoiceFilter filter) {
        int page = Math.max(0, filter.page());
        InvoiceSearch base = search(filter);
        String collection = filter.collection() == null ? null : switch (filter.collection()) {
            case "unpaid", "overdue", "paid" -> filter.collection();
            default -> null;
        };
        InvoiceSearch search = new InvoiceSearch(base.number(), base.pointOfSale(), base.cae(), base.statuses(),
                base.from(), base.to(), collection, java.time.LocalDate.now(clock.withZone(ARGENTINA)));
        List<InvoiceRow> rows = dashboard.invoices(session.tenantId(), environment, search,
                page * PAGE_SIZE, PAGE_SIZE + 1);
        boolean more = rows.size() > PAGE_SIZE;
        return new InvoicePage(more ? rows.subList(0, PAGE_SIZE) : rows, page, more);
    }

    /**
     * "0001-00000123" or "1-123" searches a point of sale and number; 14 digits, a CAE; other digits, a
     * voucher number or a receiver document. Dots, spaces and the dashes of a CUIT are ignored.
     */
    static InvoiceSearch search(InvoiceFilter filter) {
        String query = filter.query() == null ? "" : filter.query().strip().replace(".", "").replace(" ", "");
        Long number = null;
        Integer pointOfSale = null;
        String cae = null;
        var match = POINT_AND_NUMBER.matcher(query);
        if (match.matches()) {
            pointOfSale = Integer.parseInt(match.group(1));
            number = Long.parseLong(match.group(2));
        } else {
            String digits = query.replace("-", "");
            if (digits.length() == 14 && digits.chars().allMatch(Character::isDigit)) {
                cae = digits;
            } else if (!digits.isEmpty() && digits.length() <= 11 && digits.chars().allMatch(Character::isDigit)) {
                number = Long.parseLong(digits);
            } else if (!digits.isEmpty()) {
                number = -1L; // nothing can match
            }
        }
        List<String> statuses = switch (filter.status() == null ? "" : filter.status()) {
            case "authorized" -> List.of("AUTHORIZED");
            case "rejected" -> List.of("REJECTED", "FAILED");
            case "in_progress" -> List.of("PENDING", "PROCESSING", "RECONCILING");
            default -> null;
        };
        return new InvoiceSearch(number, pointOfSale, cae, statuses, filter.from(), filter.to());
    }

    private static Double successRate(Count count) {
        long finished = count.authorized() + count.rejected();
        return finished == 0 ? null : (double) count.authorized() / finished;
    }

    private static Instant min(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }
}
