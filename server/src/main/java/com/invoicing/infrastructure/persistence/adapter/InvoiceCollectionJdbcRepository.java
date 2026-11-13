package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.InvoiceCollectionRepository;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class InvoiceCollectionJdbcRepository implements InvoiceCollectionRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;

    public InvoiceCollectionJdbcRepository(TenantTransactions transactions, JdbcClient jdbc) {
        this.transactions = transactions;
        this.jdbc = jdbc;
    }

    @Override
    public void track(UUID tenantId, UUID invoiceId, LocalDate dueDate, boolean autoRemind) {
        transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        INSERT INTO invoice_collections (invoice_id, tenant_id, due_date, auto_remind)
                        VALUES (:invoiceId, :tenantId, :dueDate, :autoRemind)
                        ON CONFLICT (invoice_id) DO UPDATE
                            SET due_date = EXCLUDED.due_date, auto_remind = EXCLUDED.auto_remind
                        """)
                .param("invoiceId", invoiceId)
                .param("tenantId", tenantId)
                .param("dueDate", dueDate)
                .param("autoRemind", autoRemind)
                .update());
    }

    @Override
    public Optional<Collection> find(UUID tenantId, UUID invoiceId) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        SELECT invoice_id, due_date, auto_remind, paid_at, reminders_sent, last_reminder_at
                        FROM invoice_collections WHERE invoice_id = :invoiceId
                        """)
                .param("invoiceId", invoiceId)
                .query((rs, row) -> new Collection(
                        rs.getObject("invoice_id", UUID.class),
                        rs.getObject("due_date", LocalDate.class),
                        rs.getBoolean("auto_remind"),
                        instant(rs.getObject("paid_at", OffsetDateTime.class)),
                        rs.getInt("reminders_sent"),
                        instant(rs.getObject("last_reminder_at", OffsetDateTime.class))))
                .optional());
    }

    @Override
    public void markPaid(UUID tenantId, UUID invoiceId, Instant paidAt) {
        transactions.executeInNewTransaction(tenantId, () -> jdbc
                .sql("UPDATE invoice_collections SET paid_at = :paidAt WHERE invoice_id = :invoiceId")
                .param("paidAt", paidAt == null ? null : paidAt.atOffset(ZoneOffset.UTC))
                .param("invoiceId", invoiceId)
                .update());
    }

    @Override
    public void recordReminder(UUID tenantId, UUID invoiceId, Instant at) {
        transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        UPDATE invoice_collections
                        SET reminders_sent = reminders_sent + 1, last_reminder_at = :at
                        WHERE invoice_id = :invoiceId
                        """)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("invoiceId", invoiceId)
                .update());
    }

    @Override
    public void untrack(UUID tenantId, UUID invoiceId) {
        transactions.executeInNewTransaction(tenantId, () -> jdbc
                .sql("DELETE FROM invoice_collections WHERE invoice_id = :invoiceId")
                .param("invoiceId", invoiceId)
                .update());
    }

    @Override
    public List<DueReminder> dueAutomaticReminders(LocalDate today, int limit) {
        List<UUID> tenants = jdbc.sql("SELECT id FROM tenants WHERE status = 'ACTIVE' ORDER BY id")
                .query(UUID.class)
                .list();
        List<DueReminder> found = new ArrayList<>();
        for (UUID tenantId : tenants) {
            int remaining = limit - found.size();
            if (remaining <= 0) {
                break;
            }
            found.addAll(transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                            SELECT c.invoice_id, i.environment
                            FROM invoice_collections c JOIN invoices i ON i.id = c.invoice_id
                            WHERE c.auto_remind AND c.paid_at IS NULL AND c.reminders_sent = 0
                              AND c.due_date < :today AND i.status = 'AUTHORIZED'
                            ORDER BY c.due_date
                            LIMIT :remaining
                            """)
                    .param("today", today)
                    .param("remaining", remaining)
                    .query((rs, row) -> new DueReminder(tenantId, rs.getObject("invoice_id", UUID.class),
                            Environment.valueOf(rs.getString("environment"))))
                    .list()));
        }
        return found;
    }

    private static Instant instant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }
}
