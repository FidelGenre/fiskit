package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.in.PlatformAdminUseCase.AdminAction;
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
 * Lecturas entre empresas para el panel de admin. invoices tiene Row Level Security: para contar las
 * facturas de todas las empresas, la transacción activa app.platform_admin, que la política
 * platform_admin_read (V5) solo acepta para LEER. Termina con la transacción.
 *
 * <p>Cross-company reads for the admin panel. To count invoices across companies, the transaction
 * sets app.platform_admin, which the platform_admin_read policy accepts for reads only.
 */
@Repository
public class PlatformJdbcRepository implements PlatformRepository {

    private static final String SELECT_COMPANY = """
            SELECT t.id, t.legal_name, t.contact_email, t.status, t.created_at,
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
    public void registerAction(UUID adminId, String action, UUID companyId, String detail) {
        jdbc.sql("INSERT INTO admin_audit_log (admin_id, action, tenant_id, details) VALUES (:admin, :action, :company, :detail)")
                .param("admin", adminId)
                .param("action", action)
                .param("company", companyId)
                .param("detail", detail)
                .update();
    }

    @Override
    public List<AdminAction> actions(int limit) {
        return jdbc.sql("""
                        SELECT l.id, a.email, l.action, l.tenant_id, t.legal_name, l.details, l.created_at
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

    /** Ejecuta en una transacción de solo lectura con el permiso de admin activo. */
    private <T> T asAdmin(Supplier<T> query) {
        return transaction.execute(status -> {
            jdbc.sql("SELECT set_config('app.platform_admin', 'on', true)").query(String.class).single();
            return query.get();
        });
    }

    private static AdminCompany company(ResultSet rs, int row) throws SQLException {
        return new AdminCompany(rs.getObject("id", UUID.class), rs.getString("legal_name"),
                rs.getString("contact_email"), CompanyStatus.from(rs.getString("status")), instant(rs, "created_at"),
                rs.getString("owner_name"), rs.getString("owner_email"), rs.getBoolean("verified"),
                instant(rs, "last_login_at"), rs.getLong("api_keys"), rs.getLong("monthly_invoices"),
                rs.getLong("total_invoices"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    /** Lo que escribe el admin se busca literal: % y _ no son comodines. */
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
