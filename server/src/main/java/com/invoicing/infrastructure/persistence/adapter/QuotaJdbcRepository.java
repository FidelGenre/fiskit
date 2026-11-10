package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.QuotaRepository;
import com.invoicing.domain.billing.Plan;
import com.invoicing.domain.billing.Subscription;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class QuotaJdbcRepository implements QuotaRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;

    public QuotaJdbcRepository(TenantTransactions transactions, JdbcClient jdbc) {
        this.transactions = transactions;
        this.jdbc = jdbc;
    }

    @Override
    public Subscription subscription(UUID tenantId) {
        return jdbc.sql("SELECT plan, custom_monthly_quota FROM tenants WHERE id = :id")
                .param("id", tenantId)
                .query((rs, row) -> new Subscription(Plan.from(rs.getString("plan")),
                        rs.getObject("custom_monthly_quota", Integer.class)))
                .optional()
                .orElseGet(Subscription::free);
    }

    @Override
    public long liveUsage(UUID tenantId, UUID credentialId, Instant from) {
        // The credential is read with the tenant's RLS; the invoices of its CUIT are counted in every
        // company through the quota_check_read policy, enabled only for this transaction
        return transactions.executeInNewTransaction(tenantId, () -> {
            jdbc.sql("SELECT set_config('app.quota_check', 'on', true)").query(String.class).single();
            return jdbc.sql("""
                            SELECT count(*)
                            FROM invoices i
                            WHERE i.environment = 'LIVE'
                              AND i.issuer_cuit_hash = (SELECT c.cuit_hash FROM credentials c WHERE c.id = :credentialId)
                              AND i.created_at >= :from
                              AND i.status IN ('AUTHORIZED', 'PROCESSING', 'RECONCILING')
                            """)
                    .param("credentialId", credentialId)
                    .param("from", from.atOffset(ZoneOffset.UTC))
                    .query(Long.class)
                    .single();
        });
    }

    @Override
    public List<Long> authorizedUsagePerCuit(UUID tenantId, Instant from, Instant to) {
        return transactions.executeInNewTransaction(tenantId, () -> {
            jdbc.sql("SELECT set_config('app.quota_check', 'on', true)").query(String.class).single();
            return jdbc.sql("""
                            SELECT (SELECT count(*)
                                    FROM invoices i
                                    WHERE i.environment = 'LIVE'
                                      AND i.issuer_cuit_hash = c.cuit_hash
                                      AND i.created_at >= :from
                                      AND i.created_at < :to
                                      AND i.status = 'AUTHORIZED')
                            FROM (SELECT DISTINCT cuit_hash FROM credentials WHERE environment = 'LIVE') c
                            """)
                    .param("from", from.atOffset(ZoneOffset.UTC))
                    .param("to", to.atOffset(ZoneOffset.UTC))
                    .query(Long.class)
                    .list();
        });
    }

    @Override
    public boolean hasOverdueOverage(UUID tenantId, Instant now) {
        return Boolean.TRUE.equals(jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM overage_charges
                                       WHERE tenant_id = :id AND status = 'PENDING' AND due_at < :now)
                        """)
                .param("id", tenantId)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .query(Boolean.class)
                .single());
    }

    @Override
    public boolean registerNotice(UUID tenantId, UUID credentialId, LocalDate period, int threshold) {
        return jdbc.sql("""
                        INSERT INTO quota_notices (tenant_id, credential_id, period, threshold)
                        VALUES (:tenantId, :credentialId, :period, :threshold)
                        ON CONFLICT DO NOTHING
                        """)
                .param("tenantId", tenantId)
                .param("credentialId", credentialId)
                .param("period", period)
                .param("threshold", threshold)
                .update() == 1;
    }
}
