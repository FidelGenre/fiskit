package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceRow;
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

/** Dashboard queries. Row Level Security restricts each one to the transaction's tenant. */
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
    public List<InvoiceRow> invoices(UUID tenantId, Environment environment, InvoiceSearch search, int offset,
            int limit) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, created_at, voucher_date, point_of_sale, voucher_type, voucher_number, status,
                       receiver_doc_type, receiver_doc_number, total_amount, currency_id, cae, cae_due_date,
                       authority_errors -> 0 ->> 'message' AS first_error
                FROM invoices
                WHERE environment = :environment
                """);
        var params = new java.util.HashMap<String, Object>();
        params.put("environment", environment.name());
        if (search.pointOfSale() != null) {
            sql.append(" AND point_of_sale = :pointOfSale AND voucher_number = :number");
            params.put("pointOfSale", search.pointOfSale());
            params.put("number", search.number());
        } else if (search.number() != null) {
            sql.append(" AND (voucher_number = :number OR receiver_doc_number = :number)");
            params.put("number", search.number());
        }
        if (search.cae() != null) {
            sql.append(" AND cae = :cae");
            params.put("cae", search.cae());
        }
        if (search.statuses() != null) {
            sql.append(" AND status IN (:statuses)");
            params.put("statuses", search.statuses());
        }
        if (search.from() != null) {
            sql.append(" AND voucher_date >= :from");
            params.put("from", search.from());
        }
        if (search.to() != null) {
            sql.append(" AND voucher_date <= :to");
            params.put("to", search.to());
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset");
        params.put("limit", limit);
        params.put("offset", offset);
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql(sql.toString())
                .params(params)
                .query((rs, row) -> new InvoiceRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("voucher_date", java.time.LocalDate.class),
                        rs.getInt("point_of_sale"),
                        VoucherKind.fromCode(rs.getInt("voucher_type")),
                        rs.getObject("voucher_number", Long.class),
                        rs.getString("status"),
                        documentKind(rs.getInt("receiver_doc_type")),
                        rs.getLong("receiver_doc_number"),
                        rs.getBigDecimal("total_amount"),
                        rs.getString("currency_id"),
                        rs.getString("cae"),
                        rs.getObject("cae_due_date", java.time.LocalDate.class),
                        rs.getString("first_error")))
                .list());
    }

    private static DocumentKind documentKind(int code) {
        for (DocumentKind kind : DocumentKind.values()) {
            if (kind.code() == code) {
                return kind;
            }
        }
        return DocumentKind.FINAL_CONSUMER;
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
