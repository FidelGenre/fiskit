package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceEvent;
import com.invoicing.application.port.out.DashboardRepository;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Consultas del dashboard. Row Level Security limita cada una al tenant de la transacción. */
@Repository
public class DashboardJdbcRepository implements DashboardRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;

    public DashboardJdbcRepository(TenantTransactions transactions, JdbcClient jdbc) {
        this.transactions = transactions;
        this.jdbc = jdbc;
    }

    @Override
    public Count count(UUID tenantId, Environment environment, Instant from, Instant until) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        SELECT count(*) FILTER (WHERE status = 'AUTHORIZED') AS authorized,
                               count(*) FILTER (WHERE status = 'REJECTED') AS rejected,
                               count(*) FILTER (WHERE status IN ('PENDING', 'PROCESSING', 'RECONCILING')) AS in_progress
                        FROM invoices
                        WHERE environment = :environment AND created_at >= :from AND created_at < :until
                        """)
                .param("environment", environment.name())
                .param("from", from.atOffset(ZoneOffset.UTC))
                .param("until", until.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new Count(rs.getLong("authorized"), rs.getLong("rejected"), rs.getLong("in_progress")))
                .single());
    }

    @Override
    public List<InvoiceEvent> recentEvents(UUID tenantId, Environment environment, int limit) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        SELECT l.id, l.invoice_id, l.created_at, l.event_type, l.previous_status, l.new_status,
                               l.authority_operation, l.error_code, l.error_message,
                               i.point_of_sale, i.voucher_type, i.voucher_number
                        FROM invoice_logs l JOIN invoices i ON i.id = l.invoice_id
                        WHERE i.environment = :environment
                        ORDER BY l.id DESC
                        LIMIT :limit
                        """)
                .param("environment", environment.name())
                .param("limit", limit)
                .query((rs, row) -> new InvoiceEvent(
                        rs.getLong("id"),
                        rs.getObject("invoice_id", UUID.class),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        rs.getString("event_type"),
                        rs.getString("previous_status"),
                        rs.getString("new_status"),
                        rs.getString("authority_operation"),
                        rs.getString("error_code"),
                        rs.getString("error_message"),
                        rs.getInt("point_of_sale"),
                        VoucherKind.fromCode(rs.getInt("voucher_type")),
                        rs.getObject("voucher_number", Long.class)))
                .list());
    }
}
