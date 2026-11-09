package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.BillingRepository;
import com.invoicing.domain.billing.Plan;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** subscriptions and billing_payments; like tenants, without RLS (written by the payment provider's notices). */
@Repository
public class BillingJdbcRepository implements BillingRepository {

    private static final String COLUMNS = """
            tenant_id, provider_id, plan, status, payer_email, current_period_end, plan_at_period_end
            """;

    private final JdbcClient jdbc;

    public BillingJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<SubscriptionRecord> find(UUID tenantId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM subscriptions WHERE tenant_id = :id")
                .param("id", tenantId)
                .query(BillingJdbcRepository::map)
                .optional();
    }

    @Override
    public Optional<SubscriptionRecord> findByProviderId(String providerId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM subscriptions WHERE provider_id = :id")
                .param("id", providerId)
                .query(BillingJdbcRepository::map)
                .optional();
    }

    @Override
    public void save(SubscriptionRecord s) {
        jdbc.sql("""
                        INSERT INTO subscriptions (tenant_id, provider_id, plan, status, payer_email,
                            current_period_end, plan_at_period_end)
                        VALUES (:tenantId, :providerId, :plan, :status, :email, :periodEnd, :next)
                        ON CONFLICT (tenant_id) DO UPDATE SET
                            provider_id = EXCLUDED.provider_id, plan = EXCLUDED.plan, status = EXCLUDED.status,
                            payer_email = EXCLUDED.payer_email, current_period_end = EXCLUDED.current_period_end,
                            plan_at_period_end = EXCLUDED.plan_at_period_end
                        """)
                .param("tenantId", s.tenantId())
                .param("providerId", s.providerId())
                .param("plan", s.plan().code())
                .param("status", s.status().name())
                .param("email", s.payerEmail())
                .param("periodEnd", s.currentPeriodEnd() == null ? null : s.currentPeriodEnd().atOffset(ZoneOffset.UTC))
                .param("next", s.planAtPeriodEnd() == null ? null : s.planAtPeriodEnd().code())
                .update();
    }

    @Override
    public void changePlan(UUID tenantId, Plan plan) {
        jdbc.sql("UPDATE tenants SET plan = :plan, custom_monthly_quota = NULL WHERE id = :id")
                .param("plan", plan.code())
                .param("id", tenantId)
                .update();
    }

    @Override
    public boolean registerPayment(String providerId, UUID tenantId, String kind, Plan plan, BigDecimal amount) {
        return jdbc.sql("""
                        INSERT INTO billing_payments (provider_id, tenant_id, kind, plan, amount, status)
                        VALUES (:id, :tenantId, :kind, :plan, :amount, 'APPROVED')
                        ON CONFLICT DO NOTHING
                        """)
                .param("id", providerId)
                .param("tenantId", tenantId)
                .param("kind", kind)
                .param("plan", plan.code())
                .param("amount", amount)
                .update() == 1;
    }

    @Override
    public List<SubscriptionRecord> withChangeDue(Instant now) {
        return jdbc.sql("SELECT " + COLUMNS + """
                         FROM subscriptions
                        WHERE plan_at_period_end IS NOT NULL
                          AND (current_period_end IS NULL OR current_period_end <= :now)
                        """)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .query(BillingJdbcRepository::map)
                .list();
    }

    private static SubscriptionRecord map(ResultSet rs, int row) throws SQLException {
        OffsetDateTime end = rs.getObject("current_period_end", OffsetDateTime.class);
        String next = rs.getString("plan_at_period_end");
        return new SubscriptionRecord(rs.getObject("tenant_id", UUID.class), rs.getString("provider_id"),
                Plan.from(rs.getString("plan")), Status.valueOf(rs.getString("status")), rs.getString("payer_email"),
                end == null ? null : end.toInstant(), next == null ? null : Plan.from(next));
    }
}
