package com.invoicing.infrastructure.persistence.adapter;

import static com.invoicing.infrastructure.persistence.adapter.PlatformJdbcRepository.LIVE_INVOICE_COLUMNS;
import static com.invoicing.infrastructure.persistence.adapter.PlatformJdbcRepository.instant;

import com.invoicing.application.port.in.AdminToolsUseCase.Billing;
import com.invoicing.application.port.in.AdminToolsUseCase.BillingOverview;
import com.invoicing.application.port.in.AdminToolsUseCase.Connection;
import com.invoicing.application.port.in.AdminToolsUseCase.DailySignups;
import com.invoicing.application.port.in.AdminToolsUseCase.FailedEmail;
import com.invoicing.application.port.in.AdminToolsUseCase.Funnel;
import com.invoicing.application.port.in.AdminToolsUseCase.Grant;
import com.invoicing.application.port.in.AdminToolsUseCase.InvoiceCounts;
import com.invoicing.application.port.in.AdminToolsUseCase.Overage;
import com.invoicing.application.port.in.AdminToolsUseCase.Payment;
import com.invoicing.application.port.in.AdminToolsUseCase.Profile;
import com.invoicing.application.port.in.AdminToolsUseCase.Subscription;
import com.invoicing.application.port.in.AdminToolsUseCase.SystemHealth;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminAction;
import com.invoicing.application.port.in.PlatformAdminUseCase.ExpiringCertificate;
import com.invoicing.application.port.in.PlatformAdminUseCase.LiveInvoice;
import com.invoicing.application.port.out.AdminToolsRepository;
import com.invoicing.domain.billing.Plan;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The admin tools' queries. Reads of tables with Row Level Security run in a read-only transaction with
 * app.platform_admin on, like {@link PlatformJdbcRepository}; removals call the database functions of V23.
 */
@Repository
public class AdminToolsJdbcRepository implements AdminToolsRepository {

    /** A live voucher that may exist at the tax authority: it has to be kept. */
    private static final String KEPT_INVOICE = " i.environment = 'LIVE' AND i.status NOT IN ('REJECTED', 'FAILED')";

    private static final String SUBSCRIPTION_SELECT = """
            SELECT s.tenant_id, t.legal_name, s.plan, s.status, s.payer_email, s.current_period_end,
                   s.plan_at_period_end, s.created_at
            FROM subscriptions s JOIN tenants t ON t.id = s.tenant_id
            """;
    private static final String PAYMENT_SELECT = """
            SELECT p.provider_id, p.tenant_id, t.legal_name, p.kind, p.plan, p.amount, p.status, p.created_at
            FROM billing_payments p JOIN tenants t ON t.id = p.tenant_id
            """;
    private static final String OVERAGE_SELECT = """
            SELECT o.tenant_id, t.legal_name, o.period, o.extra_invoices, o.amount, o.status, o.due_at
            FROM overage_charges o JOIN tenants t ON t.id = o.tenant_id
            """;

    private final JdbcClient jdbc;
    private final TransactionTemplate read;
    private final TransactionTemplate write;

    public AdminToolsJdbcRepository(JdbcClient jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.read = new TransactionTemplate(transactionManager);
        this.read.setReadOnly(true);
        this.write = new TransactionTemplate(transactionManager);
    }

    @Override
    public Optional<Instant> planGrantedUntil(UUID companyId) {
        return jdbc.sql("SELECT plan_granted_until FROM tenants WHERE id = :id")
                .param("id", companyId)
                .query((rs, row) -> Optional.ofNullable(instant(rs, "plan_granted_until")))
                .optional()
                .flatMap(value -> value);
    }

    @Override
    public Optional<Profile> profile(UUID companyId) {
        return asAdmin(() -> jdbc.sql("""
                        SELECT legal_name, vat_condition, address, activity_start
                        FROM issuer_profiles WHERE tenant_id = :id
                        """)
                .param("id", companyId)
                .query((rs, row) -> new Profile(rs.getString("legal_name"), rs.getString("vat_condition"),
                        rs.getString("address"), date(rs, "activity_start")))
                .optional());
    }

    @Override
    public List<Connection> connections(UUID companyId) {
        return asAdmin(() -> jdbc.sql("""
                        SELECT environment, kind, status, valid_until, created_at
                        FROM credentials WHERE tenant_id = :id
                        ORDER BY (status = 'ACTIVE') DESC, created_at DESC
                        LIMIT 20
                        """)
                .param("id", companyId)
                .query((rs, row) -> new Connection(rs.getString("environment"), rs.getString("kind"),
                        rs.getString("status"), instant(rs, "valid_until"), instant(rs, "created_at")))
                .list());
    }

    @Override
    public List<LiveInvoice> invoices(UUID companyId, int limit) {
        return asAdmin(() -> jdbc.sql("""
                        SELECT """ + LIVE_INVOICE_COLUMNS + """
                        FROM invoices i JOIN tenants t ON t.id = i.tenant_id
                        WHERE i.tenant_id = :id
                        ORDER BY i.created_at DESC
                        LIMIT :limit
                        """)
                .param("id", companyId)
                .param("limit", limit)
                .query(PlatformJdbcRepository::liveInvoice)
                .list());
    }

    @Override
    public InvoiceCounts counts(UUID companyId) {
        return asAdmin(() -> jdbc.sql("""
                        SELECT count(*) FILTER (WHERE environment = 'LIVE' AND status = 'AUTHORIZED') AS live_ok,
                               count(*) FILTER (WHERE environment = 'LIVE' AND status = 'REJECTED') AS live_rejected,
                               count(*) FILTER (WHERE environment = 'TEST' AND status = 'AUTHORIZED') AS test_ok,
                               count(*) FILTER (WHERE environment = 'TEST' AND status = 'REJECTED') AS test_rejected
                        FROM invoices WHERE tenant_id = :id
                        """)
                .param("id", companyId)
                .query((rs, row) -> new InvoiceCounts(rs.getLong("live_ok"), rs.getLong("live_rejected"),
                        rs.getLong("test_ok"), rs.getLong("test_rejected")))
                .single());
    }

    @Override
    public List<AdminAction> actions(UUID companyId, int limit) {
        return jdbc.sql("""
                        SELECT l.id, a.email, l.action, l.tenant_id, coalesce(t.legal_name, l.tenant_name) AS legal_name,
                               l.details, l.created_at
                        FROM admin_audit_log l
                        JOIN platform_admins a ON a.id = l.admin_id
                        LEFT JOIN tenants t ON t.id = l.tenant_id
                        WHERE l.tenant_id = :id
                        ORDER BY l.id DESC
                        LIMIT :limit
                        """)
                .param("id", companyId)
                .param("limit", limit)
                .query((rs, row) -> new AdminAction(rs.getLong("id"), rs.getString("email"), rs.getString("action"),
                        rs.getObject("tenant_id", UUID.class), rs.getString("legal_name"), rs.getString("details"),
                        instant(rs, "created_at")))
                .list();
    }

    @Override
    public Billing billing(UUID companyId) {
        Subscription subscription = jdbc.sql(SUBSCRIPTION_SELECT + " WHERE s.tenant_id = :id")
                .param("id", companyId)
                .query(AdminToolsJdbcRepository::subscription)
                .optional().orElse(null);
        List<Payment> payments = jdbc.sql(PAYMENT_SELECT + " WHERE p.tenant_id = :id ORDER BY p.created_at DESC LIMIT 20")
                .param("id", companyId)
                .query(AdminToolsJdbcRepository::payment)
                .list();
        List<Overage> overages = jdbc.sql(OVERAGE_SELECT
                        + " WHERE o.tenant_id = :id AND o.status <> 'NONE' ORDER BY o.period DESC LIMIT 12")
                .param("id", companyId)
                .query(AdminToolsJdbcRepository::overage)
                .list();
        return new Billing(subscription, payments, overages);
    }

    @Override
    public boolean hasTaxRecords(UUID companyId) {
        return asAdmin(() -> jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM invoices i WHERE i.tenant_id = :id AND """ + KEPT_INVOICE + """
                               ) OR EXISTS (SELECT 1 FROM billing_payments p WHERE p.tenant_id = :id)
                        """)
                .param("id", companyId)
                .query(Boolean.class)
                .single());
    }

    @Override
    public boolean hasActiveSubscription(UUID companyId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM subscriptions WHERE tenant_id = :id AND status = 'ACTIVE')")
                .param("id", companyId)
                .query(Boolean.class)
                .single();
    }

    @Override
    public Funnel funnel(Instant from, int days, ZoneId zone) {
        return asAdmin(() -> {
            OffsetDateTime since = from.atOffset(ZoneOffset.UTC);
            List<DailySignups> daily = jdbc.sql("""
                            SELECT d::date AS day, count(t.id) AS companies
                            FROM generate_series((:from AT TIME ZONE :zone)::date, (now() AT TIME ZONE :zone)::date,
                                                 interval '1 day') d
                            LEFT JOIN tenants t ON (t.created_at AT TIME ZONE :zone)::date = d::date
                            GROUP BY d
                            ORDER BY d
                            """)
                    .param("from", since)
                    .param("zone", zone.getId())
                    .query((rs, row) -> new DailySignups(date(rs, "day"), rs.getLong("companies")))
                    .list();
            return jdbc.sql("""
                            SELECT count(*) AS signed_up,
                                   count(*) FILTER (WHERE EXISTS (SELECT 1 FROM users u
                                       WHERE u.tenant_id = c.id AND u.email_verified_at IS NOT NULL)) AS verified,
                                   count(*) FILTER (WHERE EXISTS (SELECT 1 FROM credentials k
                                       WHERE k.tenant_id = c.id)) AS connected,
                                   count(*) FILTER (WHERE EXISTS (SELECT 1 FROM invoices i
                                       WHERE i.tenant_id = c.id AND i.environment = 'TEST'
                                         AND i.status = 'AUTHORIZED')) AS test_invoice,
                                   count(*) FILTER (WHERE EXISTS (SELECT 1 FROM invoices i
                                       WHERE i.tenant_id = c.id AND i.environment = 'LIVE'
                                         AND i.status = 'AUTHORIZED')) AS live_invoice,
                                   count(*) FILTER (WHERE EXISTS (SELECT 1 FROM billing_payments p
                                       WHERE p.tenant_id = c.id)) AS paying
                            FROM tenants c
                            WHERE c.created_at >= :from
                            """)
                    .param("from", since)
                    .query((rs, row) -> new Funnel(days, rs.getLong("signed_up"), rs.getLong("verified"),
                            rs.getLong("connected"), rs.getLong("test_invoice"), rs.getLong("live_invoice"),
                            rs.getLong("paying"), daily))
                    .single();
        });
    }

    @Override
    public BillingOverview billingOverview(Instant monthStart, int limit) {
        List<Subscription> subscriptions = jdbc.sql(SUBSCRIPTION_SELECT
                        + " ORDER BY (s.status = 'ACTIVE') DESC, s.created_at DESC LIMIT :limit")
                .param("limit", limit)
                .query(AdminToolsJdbcRepository::subscription)
                .list();
        List<Payment> payments = jdbc.sql(PAYMENT_SELECT + " ORDER BY p.created_at DESC LIMIT :limit")
                .param("limit", limit)
                .query(AdminToolsJdbcRepository::payment)
                .list();
        List<Overage> overages = jdbc.sql(OVERAGE_SELECT
                        + " WHERE o.status = 'PENDING' ORDER BY o.due_at NULLS LAST LIMIT :limit")
                .param("limit", limit)
                .query(AdminToolsJdbcRepository::overage)
                .list();
        List<Grant> grants = jdbc.sql("""
                        SELECT id, legal_name, plan, plan_granted_until FROM tenants
                        WHERE plan_granted_until IS NOT NULL
                        ORDER BY plan_granted_until
                        LIMIT :limit
                        """)
                .param("limit", limit)
                .query((rs, row) -> new Grant(rs.getObject("id", UUID.class), rs.getString("legal_name"),
                        rs.getString("plan"), instant(rs, "plan_granted_until")))
                .list();
        java.math.BigDecimal collected = jdbc.sql(
                        "SELECT coalesce(sum(amount), 0) FROM billing_payments WHERE created_at >= :from")
                .param("from", monthStart.atOffset(ZoneOffset.UTC))
                .query(java.math.BigDecimal.class)
                .single();
        return new BillingOverview(subscriptions, payments, overages, grants, collected);
    }

    @Override
    public SystemHealth system(Instant since, Instant stuckBefore, Instant certificatesBefore,
            Instant unverifiedBefore) {
        return asAdmin(() -> {
            OffsetDateTime from = since.atOffset(ZoneOffset.UTC);
            List<FailedEmail> failed = jdbc.sql("""
                            SELECT left(recipient, 1) || '***' || substring(recipient from position('@' in recipient))
                                       AS recipient,
                                   subject, last_error, created_at
                            FROM email_outbox
                            WHERE status = 'FAILED' AND created_at >= :from
                            ORDER BY created_at DESC
                            LIMIT 10
                            """)
                    .param("from", from)
                    .query((rs, row) -> new FailedEmail(rs.getString("recipient"), rs.getString("subject"),
                            rs.getString("last_error"), instant(rs, "created_at")))
                    .list();
            List<ExpiringCertificate> certificates = jdbc.sql("""
                            SELECT t.legal_name, c.environment, c.valid_until
                            FROM credentials c JOIN tenants t ON t.id = c.tenant_id
                            WHERE c.status = 'ACTIVE' AND c.valid_until IS NOT NULL AND c.valid_until < :before
                              AND t.status <> 'CLOSED'
                            ORDER BY c.valid_until
                            """)
                    .param("before", certificatesBefore.atOffset(ZoneOffset.UTC))
                    .query((rs, row) -> new ExpiringCertificate(rs.getString("legal_name"),
                            rs.getString("environment"), instant(rs, "valid_until")))
                    .list();
            return jdbc.sql("""
                            SELECT (SELECT count(*) FROM email_outbox WHERE status = 'PENDING') AS emails_pending,
                                   (SELECT min(created_at) FROM email_outbox WHERE status = 'PENDING') AS oldest_pending,
                                   (SELECT count(*) FROM email_outbox
                                        WHERE status = 'FAILED' AND created_at >= :from) AS emails_failed,
                                   (SELECT count(*) FROM webhook_deliveries
                                        WHERE status = 'FAILED' AND created_at >= :from) AS webhooks_failed,
                                   (SELECT count(*) FROM invoices
                                        WHERE (status IN ('PROCESSING', 'RECONCILING') AND updated_at < :stuck)
                                           OR (status = 'PENDING' AND retry_at IS NOT NULL)) AS stuck,
                                   (SELECT count(*) FROM invoices
                                        WHERE environment = 'LIVE' AND status = 'REJECTED'
                                          AND created_at >= :from) AS live_rejected
                            """)
                    .param("from", from)
                    .param("stuck", stuckBefore.atOffset(ZoneOffset.UTC))
                    .query((rs, row) -> new SystemHealth(rs.getLong("emails_pending"), instant(rs, "oldest_pending"),
                            rs.getLong("emails_failed"), failed, rs.getLong("webhooks_failed"), rs.getLong("stuck"),
                            rs.getLong("live_rejected"), certificates, staleQuery(unverifiedBefore).size()))
                    .single();
        });
    }

    @Override
    public Optional<UUID> owner(UUID companyId) {
        return jdbc.sql("SELECT id FROM users WHERE tenant_id = :id ORDER BY created_at LIMIT 1")
                .param("id", companyId)
                .query(UUID.class)
                .optional();
    }

    @Override
    public boolean markVerified(UUID userId) {
        return jdbc.sql("UPDATE users SET email_verified_at = now() WHERE id = :id AND email_verified_at IS NULL")
                .param("id", userId)
                .update() == 1;
    }

    @Override
    public void grantPlan(UUID companyId, Plan plan, Instant until) {
        jdbc.sql("""
                        UPDATE tenants SET plan = :plan, custom_monthly_quota = NULL, plan_granted_until = :until
                        WHERE id = :id
                        """)
                .param("plan", plan.code())
                .param("until", until.atOffset(ZoneOffset.UTC))
                .param("id", companyId)
                .update();
    }

    @Override
    public void purge(UUID companyId) {
        write.executeWithoutResult(status -> jdbc.sql("SELECT purge_company(:id)::text")
                .param("id", companyId)
                .query((rs, row) -> 1)
                .single());
    }

    @Override
    public void close(UUID companyId) {
        write.executeWithoutResult(status -> jdbc.sql("SELECT close_company(:id)::text")
                .param("id", companyId)
                .query((rs, row) -> 1)
                .single());
    }

    @Override
    public List<UUID> staleUnverified(Instant before) {
        return asAdmin(() -> staleQuery(before));
    }

    @Override
    public int endGrants(Instant now) {
        return write.execute(status -> {
            OffsetDateTime at = now.atOffset(ZoneOffset.UTC);
            // Subscribed meanwhile: back to what they pay for
            int subscribed = jdbc.sql("""
                            UPDATE tenants t SET plan = s.plan, plan_granted_until = NULL
                            FROM subscriptions s
                            WHERE s.tenant_id = t.id AND s.status = 'ACTIVE' AND t.plan_granted_until < :now
                            """)
                    .param("now", at)
                    .update();
            int free = jdbc.sql("""
                            UPDATE tenants SET plan = 'FREE', custom_monthly_quota = NULL, plan_granted_until = NULL
                            WHERE plan_granted_until < :now
                            """)
                    .param("now", at)
                    .update();
            return subscribed + free;
        });
    }

    /** Must run inside {@link #asAdmin}: it looks at every company's invoices. */
    private List<UUID> staleQuery(Instant before) {
        return jdbc.sql("""
                        SELECT t.id FROM tenants t
                        WHERE t.created_at < :before AND t.status <> 'CLOSED'
                          AND NOT EXISTS (SELECT 1 FROM users u WHERE u.tenant_id = t.id
                              AND (u.email_verified_at IS NOT NULL OR u.last_login_at >= :before))
                          AND NOT EXISTS (SELECT 1 FROM invoices i WHERE i.tenant_id = t.id AND """ + KEPT_INVOICE + """
                              )
                          AND NOT EXISTS (SELECT 1 FROM billing_payments p WHERE p.tenant_id = t.id)
                          AND NOT EXISTS (SELECT 1 FROM subscriptions s WHERE s.tenant_id = t.id AND s.status = 'ACTIVE')
                        ORDER BY t.created_at
                        LIMIT 500
                        """)
                .param("before", before.atOffset(ZoneOffset.UTC))
                .query(UUID.class)
                .list();
    }

    private <T> T asAdmin(Supplier<T> query) {
        return read.execute(status -> {
            jdbc.sql("SELECT set_config('app.platform_admin', 'on', true)").query(String.class).single();
            return query.get();
        });
    }

    private static Subscription subscription(ResultSet rs, int row) throws SQLException {
        return new Subscription(rs.getObject("tenant_id", UUID.class), rs.getString("legal_name"),
                rs.getString("plan"), rs.getString("status"), rs.getString("payer_email"),
                instant(rs, "current_period_end"), rs.getString("plan_at_period_end"), instant(rs, "created_at"));
    }

    private static Payment payment(ResultSet rs, int row) throws SQLException {
        return new Payment(rs.getString("provider_id"), rs.getObject("tenant_id", UUID.class),
                rs.getString("legal_name"), rs.getString("kind"), rs.getString("plan"), rs.getBigDecimal("amount"),
                rs.getString("status"), instant(rs, "created_at"));
    }

    private static Overage overage(ResultSet rs, int row) throws SQLException {
        return new Overage(rs.getObject("tenant_id", UUID.class), rs.getString("legal_name"), date(rs, "period"),
                rs.getInt("extra_invoices"), rs.getBigDecimal("amount"), rs.getString("status"),
                instant(rs, "due_at"));
    }

    private static LocalDate date(ResultSet rs, String column) throws SQLException {
        Date value = rs.getDate(column);
        return value == null ? null : value.toLocalDate();
    }
}
