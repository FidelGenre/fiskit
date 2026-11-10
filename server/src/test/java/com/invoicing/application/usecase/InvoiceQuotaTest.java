package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.QuotaExceededException;
import com.invoicing.application.port.out.EmailOutboxPort.Email;
import com.invoicing.domain.billing.Plan;
import com.invoicing.domain.billing.Subscription;
import com.invoicing.domain.certificate.Environment;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InvoiceQuotaTest {

    // 01:00 on November 1 in Argentina (UTC-3): already the new month there
    private static final Instant NOW = Instant.parse("2026-11-01T04:00:00Z");
    private static final UUID CREDENTIAL = UUID.randomUUID();

    private final InMemoryQuotas quotas = new InMemoryQuotas();
    private final TestAccounts.InMemoryUsers users = new TestAccounts.InMemoryUsers();
    private final List<Email> emails = new ArrayList<>();
    private InvoiceQuota quota;
    private TenantContext live;

    @BeforeEach
    void prepare() {
        quota = new InvoiceQuota(quotas, users, emails::add, new EmailTemplates("FisKit", "https://fiskit.test"),
                Clock.fixed(NOW, ZoneOffset.UTC));
        var owner = users.registerCompany("Acme", "Ana", "ana@acme.test", "hash", Locale.forLanguageTag("es"));
        live = new TenantContext(owner.tenantId(), Environment.LIVE);
    }

    @Test
    void countsFromTheStartOfTheMonthInArgentinaTime() {
        quota.usage(live.tenantId(), CREDENTIAL);

        assertThat(quotas.usageQueries).containsExactly(Instant.parse("2026-11-01T03:00:00Z"));
    }

    @Test
    void freePlanStopsAtFifty() {
        quotas.usage = 49;
        assertThatCode(() -> quota.checkCanIssue(live, CREDENTIAL)).doesNotThrowAnyException();

        quotas.usage = 50;
        assertThatThrownBy(() -> quota.checkCanIssue(live, CREDENTIAL))
                .isInstanceOfSatisfying(QuotaExceededException.class, e -> assertThat(e.quota()).isEqualTo(50));
    }

    @Test
    void paidPlansKeepIssuingUnlessExtraInvoicesAreOverdue() {
        quotas.subscription = new Subscription(Plan.STARTER, null);
        quotas.usage = 800;
        assertThatCode(() -> quota.checkCanIssue(live, CREDENTIAL)).doesNotThrowAnyException();

        quotas.overdue = true;
        assertThatThrownBy(() -> quota.checkCanIssue(live, CREDENTIAL))
                .isInstanceOfSatisfying(QuotaExceededException.class, e -> assertThat(e.overdue()).isTrue());

        quotas.usage = 499;
        assertThatCode(() -> quota.checkCanIssue(live, CREDENTIAL)).doesNotThrowAnyException();
    }

    @Test
    void enterpriseUsesItsCustomQuota() {
        assertThat(new Subscription(Plan.ENTERPRISE, 25_000).monthlyQuota()).isEqualTo(25_000);
        assertThat(new Subscription(Plan.ENTERPRISE, null).monthlyQuota()).isEqualTo(10_000);
        assertThat(new Subscription(Plan.PRO, 25_000).monthlyQuota()).isEqualTo(3_000);
    }

    @Test
    void warnsOnceAtEightyPercent() {
        quotas.usage = 39;
        quota.afterIssue(live, CREDENTIAL);
        assertThat(emails).isEmpty();

        quotas.usage = 40;
        quota.afterIssue(live, CREDENTIAL);
        quotas.usage = 41;
        quota.afterIssue(live, CREDENTIAL);

        assertThat(emails).singleElement().satisfies(email -> {
            assertThat(email.recipient()).isEqualTo("ana@acme.test");
            assertThat(email.subject()).contains("80%");
            assertThat(email.text()).contains("40", "50");
        });
    }

    @Test
    void reachingTheQuotaSendsOnlyTheLimitEmail() {
        quotas.subscription = new Subscription(Plan.STARTER, null);
        quotas.usage = 500;

        quota.afterIssue(live, CREDENTIAL);
        quotas.usage = 501;
        quota.afterIssue(live, CREDENTIAL);

        assertThat(emails).singleElement().satisfies(email ->
                assertThat(email.text()).contains("se cobran aparte"));
    }

    @Test
    void testInvoicesAreNotCounted() {
        TenantContext test = new TenantContext(live.tenantId(), Environment.TEST);
        quotas.usage = 1_000;

        quota.checkCanIssue(test, CREDENTIAL);
        quota.afterIssue(test, CREDENTIAL);

        assertThat(quotas.usageQueries).isEmpty();
        assertThat(emails).isEmpty();
    }
}
