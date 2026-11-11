package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.NotificationSettingsRepository;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class NotificationSettingsJdbcRepository implements NotificationSettingsRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;

    public NotificationSettingsJdbcRepository(TenantTransactions transactions, JdbcClient jdbc) {
        this.transactions = transactions;
        this.jdbc = jdbc;
    }

    @Override
    public Settings find(UUID tenantId) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        SELECT invoice_copies, copy_email, failure_alerts FROM notification_settings
                        WHERE tenant_id = :tenantId
                        """)
                .param("tenantId", tenantId)
                .query((rs, row) -> new Settings(rs.getBoolean("invoice_copies"), rs.getString("copy_email"),
                        rs.getBoolean("failure_alerts")))
                .optional()
                .orElse(Settings.DEFAULT));
    }

    @Override
    public void save(UUID tenantId, Settings settings) {
        transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        INSERT INTO notification_settings (tenant_id, invoice_copies, copy_email, failure_alerts)
                        VALUES (:tenantId, :copies, :email, :alerts)
                        ON CONFLICT (tenant_id) DO UPDATE SET invoice_copies = EXCLUDED.invoice_copies,
                            copy_email = EXCLUDED.copy_email, failure_alerts = EXCLUDED.failure_alerts,
                            updated_at = now()
                        """)
                .param("tenantId", tenantId)
                .param("copies", settings.invoiceCopies())
                .param("email", settings.copyEmail())
                .param("alerts", settings.failureAlerts())
                .update());
    }
}
