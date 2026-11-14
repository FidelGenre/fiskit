package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.in.PlatformAdminUseCase.AdminAction;
import com.invoicing.domain.billing.Plan;
import com.invoicing.domain.billing.Subscription;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminCompany;
import com.invoicing.application.port.in.PlatformAdminUseCase.CompanyStatus;
import com.invoicing.application.port.in.PlatformAdminUseCase.PlatformSummary;
import com.invoicing.application.port.out.PlatformRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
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
 * Cross-company reads for the admin panel. invoices has Row Level Security: to count invoices across
 * companies, the transaction sets app.platform_admin, which the platform_admin_read policy (V5)
 * accepts only for reads. It ends with the transaction.
 */
@Repository
public class PlatformJdbcRepository implements PlatformRepository {

    static final String SELECT_COMPANY = """
            SELECT t.id, t.legal_name, t.contact_email, t.status, t.created_at, t.plan, t.custom_monthly_quota,
                   u.name AS owner_name, u.email AS owner_email, u.email_verified_at IS NOT NULL AS verified,
                   u.last_login_at,
                   (SELECT count(*) FROM api_keys k WHERE k.tenant_id = t.id AND k.revoked_at IS NULL
                        AND (k.expires_at IS NULL OR k.expires_at > now())) AS api_keys,
                   coalesce(f.month, 0) AS monthly_invoices, coalesce(f.total, 0) AS total_invoices
            FROM tenants t
            LEFT JOIN LATERAL (
                SELECT name, email, email_verified_at, last_login_at FROM users
                WHERE tenant_id = t.id ORDER BY created_at LIMIT 1
            ) u ON true
            LEFT JOIN LATERAL (
                SELECT count(*) AS total,
                       count(*) FILTER (WHERE i.status = 'AUTHORIZED' AND i.environment = 'LIVE'
                                        AND i.created_at >= :from) AS month
                FROM invoices i WHERE i.tenant_id = t.id
            ) f ON true
            """;

    /** Columns {@link #liveInvoice} reads, from invoices i joined with tenants t. */
    static final String LIVE_INVOICE_COLUMNS = " " + """
            i.id, i.created_at, i.updated_at, i.tenant_id, t.legal_name, i.environment, i.voucher_type,
            i.point_of_sale, i.voucher_number, i.status, i.total_amount, i.idempotency_key,
            i.authority_errors -> 0 ->> 'message' AS error
            """;

    private final JdbcClient jdbc;
    private final TransactionTemplate transaction;

    public PlatformJdbcRepository(JdbcClient jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setReadOnly(true);
    }

    @Override
    public PlatformSummary summary(Instant from) {
        return asAdmin(() -> jdbc.sql("""
                        SELECT (SELECT count(*) FROM tenants) AS companies,
                               (SELECT count(*) FROM tenants WHERE status = 'ACTIVE') AS active,
                               (SELECT count(*) FROM tenants WHERE status = 'SUSPENDED') AS suspended,
                               (SELECT count(*) FROM invoices WHERE status = 'AUTHORIZED' AND environment = 'LIVE'
                                    AND created_at >= :from) AS monthly_invoices
                        """)
                .param("from", from.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new PlatformSummary(rs.getLong("companies"), rs.getLong("active"),
                        rs.getLong("suspended"), rs.getLong("monthly_invoices")))
                .single());
    }

    @Override
    public List<AdminCompany> companies(String search, Instant from, int limit) {
        return asAdmin(() -> jdbc.sql(SELECT_COMPANY + """
                        WHERE :patron = '' OR t.legal_name ILIKE :patron ESCAPE '\\'
                           OR t.contact_email ILIKE :patron ESCAPE '\\'
                        ORDER BY t.created_at DESC
                        LIMIT :limit
                        """)
                .param("from", from.atOffset(ZoneOffset.UTC))
                .param("patron", search.isEmpty() ? "" : "%" + escapeLike(search) + "%")
                .param("limit", limit)
                .query(PlatformJdbcRepository::company)
                .list());
    }

    @Override
    public Optional<AdminCompany> company(UUID companyId, Instant from) {
        return asAdmin(() -> jdbc.sql(SELECT_COMPANY + " WHERE t.id = :id")
                .param("from", from.atOffset(ZoneOffset.UTC))
                .param("id", companyId)
                .query(PlatformJdbcRepository::company)
                .optional());
    }

    @Override
    public boolean changeStatus(UUID companyId, CompanyStatus current, CompanyStatus next) {
        return jdbc.sql("UPDATE tenants SET status = :next WHERE id = :id AND status = :current")
                .param("next", next.code())
                .param("current", current.code())
                .param("id", companyId)
                .update() == 1;
    }

    @Override
    public boolean changePlan(UUID companyId, Subscription subscription) {
        return jdbc.sql("UPDATE tenants SET plan = :plan, custom_monthly_quota = :quota, plan_granted_until = NULL WHERE id = :id")
                .param("plan", subscription.plan().code())
                .param("quota", subscription.customQuota())
                .param("id", companyId)
                .update() == 1;
    }

    @Override
    public void registerAction(UUID adminId, String action, UUID companyId, String detail) {
        jdbc.sql("INSERT INTO admin_audit_log (admin_id, action, tenant_id, tenant_name, details) VALUES (:admin, :action, :company, (SELECT legal_name FROM tenants WHERE id = :company), :detail)")
                .param("admin", adminId)
                .param("action", action)
                .param("company", companyId)
                .param("detail", detail)
                .update();
    }

    @Override
    public List<AdminAction> actions(int limit) {
        return jdbc.sql("""
                        SELECT l.id, a.email, l.action, l.tenant_id, coalesce(t.legal_name, l.tenant_name) AS legal_name, l.details, l.created_at
                        FROM admin_audit_log l
                        JOIN platform_admins a ON a.id = l.admin_id
                        LEFT JOIN tenants t ON t.id = l.tenant_id
                        ORDER BY l.id DESC
                        LIMIT :limit
                        """)
                .param("limit", limit)
                .query((rs, row) -> new AdminAction(rs.getLong("id"), rs.getString("email"), rs.getString("action"),
                        rs.getObject("tenant_id", UUID.class), rs.getString("legal_name"), rs.getString("details"),
                        instant(rs, "created_at")))
                .list();
    }

    @Override
    public List<com.invoicing.application.port.in.PlatformAdminUseCase.LiveInvoice> recentInvoices(int limit) {
        return asAdmin(() -> jdbc.sql("""
                        SELECT """ + LIVE_INVOICE_COLUMNS + """
                        FROM invoices i JOIN tenants t ON t.id = i.tenant_id
                        ORDER BY i.created_at DESC
                        LIMIT :limit
                        """)
                .param("limit", limit)
                .query(PlatformJdbcRepository::liveInvoice)
                .list());
    }

    @Override
    public com.invoicing.application.port.in.PlatformAdminUseCase.PlatformHealth health(Instant since) {
        return asAdmin(() -> jdbc.sql("""
                        SELECT count(*) FILTER (WHERE i.status = 'AUTHORIZED') AS authorized,
                               count(*) FILTER (WHERE i.status = 'REJECTED') AS rejected,
                               count(*) FILTER (WHERE i.status = 'FAILED') AS failed,
                               count(*) FILTER (WHERE i.status = 'PENDING' AND i.retry_at IS NOT NULL) AS retrying,
                               (SELECT count(*) FROM tenants WHERE created_at >= :since) AS new_companies,
                               (SELECT count(*) FROM billing_payments WHERE created_at >= :since) AS payments,
                               (SELECT coalesce(sum(amount), 0) FROM billing_payments WHERE created_at >= :since) AS collected
                        FROM invoices i
                        WHERE i.environment = 'LIVE' AND i.created_at >= :since
                        """)
                .param("since", since.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new com.invoicing.application.port.in.PlatformAdminUseCase.PlatformHealth(
                        rs.getLong("authorized"), rs.getLong("rejected"), rs.getLong("failed"),
                        rs.getLong("retrying"), rs.getLong("new_companies"), rs.getLong("payments"),
                        rs.getBigDecimal("collected")))
                .single());
    }

    @Override
    public List<com.invoicing.application.port.in.PlatformAdminUseCase.ExpiringCertificate> expiringCertificates(
            Instant before) {
        return asAdmin(() -> jdbc.sql("""
                        SELECT t.legal_name, c.environment, c.valid_until
                        FROM credentials c JOIN tenants t ON t.id = c.tenant_id
                        WHERE c.status = 'ACTIVE' AND c.valid_until IS NOT NULL AND c.valid_until < :before
                        ORDER BY c.valid_until
                        """)
                .param("before", before.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new com.invoicing.application.port.in.PlatformAdminUseCase.ExpiringCertificate(
                        rs.getString("legal_name"), rs.getString("environment"), instant(rs, "valid_until")))
                .list());
    }

    /** Runs in a read-only transaction with the admin permission enabled. */
    private <T> T asAdmin(Supplier<T> query) {
        return transaction.execute(status -> {
            jdbc.sql("SELECT set_config('app.platform_admin', 'on', true)").query(String.class).single();
            return query.get();
        });
    }

    static com.invoicing.application.port.in.PlatformAdminUseCase.LiveInvoice liveInvoice(ResultSet rs, int row)
            throws SQLException {
        String key = rs.getString("idempotency_key");
        String origin = key == null ? "api"
                : key.startsWith("mp:") || key.startsWith("mp-refund:") ? "mercadopago"
                : key.startsWith("billing:") ? "subscription" : "api";
        return new com.invoicing.application.port.in.PlatformAdminUseCase.LiveInvoice(
                rs.getObject("id", UUID.class), instant(rs, "created_at"), instant(rs, "updated_at"),
                rs.getObject("tenant_id", UUID.class), rs.getString("legal_name"),
                rs.getString("environment"), rs.getInt("voucher_type"), rs.getInt("point_of_sale"),
                rs.getObject("voucher_number", Long.class), rs.getString("status"),
                rs.getBigDecimal("total_amount"), origin, rs.getString("error"));
    }

    static AdminCompany company(ResultSet rs, int row) throws SQLException {
        return new AdminCompany(rs.getObject("id", UUID.class), rs.getString("legal_name"),
                rs.getString("contact_email"), CompanyStatus.from(rs.getString("status")), instant(rs, "created_at"),
                rs.getString("owner_name"), rs.getString("owner_email"), rs.getBoolean("verified"),
                instant(rs, "last_login_at"), rs.getLong("api_keys"), rs.getLong("monthly_invoices"),
                rs.getLong("total_invoices"), new Subscription(Plan.from(rs.getString("plan")),
                        rs.getObject("custom_monthly_quota", Integer.class)));
    }

    static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    /** The admin's search text is matched literally: % and _ are not wildcards. */
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
