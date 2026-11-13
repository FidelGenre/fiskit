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

    /**
     * The authorized notes of one kind that modify invoice {@code i}, found through their associated vouchers.
     * Zero for vouchers that are not invoices.
     */
    private static final String NOTE_SUM = """
            (SELECT coalesce(sum(n.total_amount), 0) FROM invoices n
             WHERE n.environment = i.environment AND n.status = 'AUTHORIZED' AND n.voucher_type IN (%s)
               AND i.voucher_number IS NOT NULL AND i.voucher_type IN (1, 6, 11)
               AND n.request_payload -> 'associatedVouchers' @> jsonb_build_array(jsonb_build_object(
                   'type', CASE i.voucher_type WHEN 1 THEN 'INVOICE_A' WHEN 6 THEN 'INVOICE_B' ELSE 'INVOICE_C' END,
                   'pointOfSale', i.point_of_sale, 'number', i.voucher_number)))""";
    static final String CREDITED = NOTE_SUM.formatted("3, 8, 13");
    static final String DEBITED = NOTE_SUM.formatted("2, 7, 12");

    /** One invoice row of the dashboard, with its payment follow-up, its notes and the customer's corrections. */
    static final String ROW_SELECT = """
            SELECT i.id, i.created_at, i.voucher_date, i.point_of_sale, i.voucher_type, i.voucher_number, i.status,
                   i.receiver_doc_type, i.receiver_doc_number, i.total_amount, i.currency_id, i.cae, i.cae_due_date,
                   i.authority_errors -> 0 ->> 'message' AS first_error,
                   i.document_details ->> 'receiverName' AS receiver_name,
                   coalesce(o.email, i.document_details ->> 'receiverEmail') AS receiver_email,
                   c.invoice_id IS NOT NULL AS followed, c.due_date, c.auto_remind, c.paid_at,
                   c.reminders_sent, c.last_reminder_at,
                   %s AS credited, %s AS debited
            FROM invoices i
            LEFT JOIN invoice_collections c ON c.invoice_id = i.id
            LEFT JOIN customer_overrides o ON o.environment = i.environment AND i.receiver_doc_type <> 99
                AND o.document_type = i.receiver_doc_type AND o.document_number = i.receiver_doc_number
            WHERE i.environment = :environment
            """.formatted(CREDITED, DEBITED);

    static InvoiceRow row(java.sql.ResultSet rs) throws java.sql.SQLException {
        java.math.BigDecimal total = rs.getBigDecimal("total_amount");
        java.math.BigDecimal credited = rs.getBigDecimal("credited");
        java.math.BigDecimal debited = rs.getBigDecimal("debited");
        VoucherKind type = VoucherKind.fromCode(rs.getInt("voucher_type"));
        return new InvoiceRow(
                rs.getObject("id", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("voucher_date", java.time.LocalDate.class),
                rs.getInt("point_of_sale"),
                type,
                rs.getObject("voucher_number", Long.class),
                rs.getString("status"),
                documentKind(rs.getInt("receiver_doc_type")),
                rs.getLong("receiver_doc_number"),
                total,
                rs.getString("currency_id"),
                rs.getString("cae"),
                rs.getObject("cae_due_date", java.time.LocalDate.class),
                rs.getString("first_error"),
                rs.getString("receiver_name"),
                rs.getString("receiver_email"),
                rs.getBoolean("followed") ? new com.invoicing.application.port.in.DashboardQueryUseCase.Collection(
                        rs.getObject("due_date", java.time.LocalDate.class),
                        rs.getBoolean("auto_remind"),
                        instant(rs.getObject("paid_at", OffsetDateTime.class)),
                        rs.getInt("reminders_sent"),
                        instant(rs.getObject("last_reminder_at", OffsetDateTime.class))) : null,
                type.name().startsWith("INVOICE_") && credited.signum() > 0
                        && total.subtract(credited).add(debited).signum() <= 0,
                credited,
                debited);
    }

    @Override
    public List<InvoiceRow> invoices(UUID tenantId, Environment environment, InvoiceSearch search, int offset,
            int limit) {
        StringBuilder sql = new StringBuilder(ROW_SELECT);
        var params = new java.util.HashMap<String, Object>();
        params.put("environment", environment.name());
        if (search.pointOfSale() != null) {
            sql.append(" AND i.point_of_sale = :pointOfSale AND i.voucher_number = :number");
            params.put("pointOfSale", search.pointOfSale());
            params.put("number", search.number());
        } else if (search.number() != null) {
            sql.append(" AND (i.voucher_number = :number OR i.receiver_doc_number = :number)");
            params.put("number", search.number());
        }
        if (search.cae() != null) {
            sql.append(" AND i.cae = :cae");
            params.put("cae", search.cae());
        }
        if (search.statuses() != null) {
            sql.append(" AND i.status IN (:statuses)");
            params.put("statuses", search.statuses());
        }
        if (search.from() != null) {
            sql.append(" AND i.voucher_date >= :from");
            params.put("from", search.from());
        }
        if (search.to() != null) {
            sql.append(" AND i.voucher_date <= :to");
            params.put("to", search.to());
        }
        if (search.collection() != null) {
            String stillOwed = " AND i.total_amount - " + CREDITED + " + " + DEBITED + " > 0";
            sql.append(switch (search.collection()) {
                case "paid" -> " AND c.paid_at IS NOT NULL";
                case "overdue" -> " AND c.invoice_id IS NOT NULL AND c.paid_at IS NULL AND c.due_date < :today" + stillOwed;
                default -> " AND c.invoice_id IS NOT NULL AND c.paid_at IS NULL" + stillOwed;
            });
            // Only authorized vouchers can be collected
            sql.append(" AND i.status = 'AUTHORIZED'");
            params.put("today", search.today());
        }
        sql.append(" ORDER BY i.created_at DESC, i.id DESC LIMIT :limit OFFSET :offset");
        params.put("limit", limit);
        params.put("offset", offset);
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql(sql.toString())
                .params(params)
                .query((rs, n) -> row(rs))
                .list());
    }

    @Override
    public List<com.invoicing.application.port.in.DashboardQueryUseCase.Customer> customers(UUID tenantId,
            Environment environment, String query, int limit) {
        // Each customer with the latest non-empty name, email and address of its invoices (a later invoice
        // without them does not erase them), what it was invoiced net of credit notes, and what it still owes.
        // Corrections made in the dashboard win. Only invoices: notes are not new sales.
        String sql = """
                WITH rows AS (
                    SELECT i.receiver_doc_type, i.receiver_doc_number, i.receiver_vat_condition_id, i.created_at,
                           i.document_details, i.total_amount, c.invoice_id IS NOT NULL AS followed, c.paid_at,
                           %s AS credited, %s AS debited
                    FROM invoices i
                    LEFT JOIN invoice_collections c ON c.invoice_id = i.id
                    WHERE i.environment = :environment AND i.status = 'AUTHORIZED' AND i.receiver_doc_type <> 99
                      AND i.receiver_doc_number > 0 AND i.voucher_type IN (1, 6, 11)
                ), g AS (
                    SELECT receiver_doc_type, receiver_doc_number,
                           (array_agg(receiver_vat_condition_id ORDER BY created_at DESC))[1] AS vat_condition_id,
                           (array_agg(document_details ->> 'receiverName' ORDER BY created_at DESC)
                               FILTER (WHERE document_details ->> 'receiverName' IS NOT NULL))[1] AS name,
                           (array_agg(document_details ->> 'receiverEmail' ORDER BY created_at DESC)
                               FILTER (WHERE document_details ->> 'receiverEmail' IS NOT NULL))[1] AS email,
                           (array_agg(document_details ->> 'receiverAddress' ORDER BY created_at DESC)
                               FILTER (WHERE document_details ->> 'receiverAddress' IS NOT NULL))[1] AS address,
                           count(*) AS invoices,
                           sum(total_amount - credited + debited) AS invoiced,
                           count(*) FILTER (WHERE followed AND paid_at IS NULL AND total_amount - credited + debited > 0)
                               AS unpaid,
                           coalesce(sum(total_amount - credited + debited)
                               FILTER (WHERE followed AND paid_at IS NULL AND total_amount - credited + debited > 0), 0)
                               AS unpaid_amount,
                           max(created_at) AS last_invoice_at
                    FROM rows
                    GROUP BY receiver_doc_type, receiver_doc_number
                )
                SELECT g.receiver_doc_type, g.receiver_doc_number, g.vat_condition_id,
                       coalesce(o.name, g.name) AS name, coalesce(o.email, g.email) AS email,
                       coalesce(o.address, g.address) AS address,
                       g.invoices, g.invoiced, g.unpaid, g.unpaid_amount, g.last_invoice_at
                FROM g
                LEFT JOIN customer_overrides o ON o.environment = :environment
                    AND o.document_type = g.receiver_doc_type AND o.document_number = g.receiver_doc_number
                """.formatted(CREDITED, DEBITED) + (query == null ? "" : """
                WHERE g.receiver_doc_number::text LIKE :prefix OR lower(coalesce(o.name, g.name)) LIKE :contains
                """) + " ORDER BY g.last_invoice_at DESC LIMIT :limit";
        var params = new java.util.HashMap<String, Object>();
        params.put("environment", environment.name());
        params.put("limit", limit);
        if (query != null) {
            String escaped = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
            params.put("prefix", escaped + "%");
            params.put("contains", "%" + escaped + "%");
        }
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql(sql)
                .params(params)
                .query((rs, row) -> new com.invoicing.application.port.in.DashboardQueryUseCase.Customer(
                        documentKind(rs.getInt("receiver_doc_type")),
                        rs.getLong("receiver_doc_number"),
                        rs.getInt("vat_condition_id"),
                        rs.getString("name"),
                        rs.getString("email"),
                        rs.getString("address"),
                        rs.getLong("invoices"),
                        rs.getBigDecimal("invoiced"),
                        rs.getLong("unpaid"),
                        rs.getBigDecimal("unpaid_amount"),
                        rs.getObject("last_invoice_at", OffsetDateTime.class).toInstant()))
                .list());
    }

    static Instant instant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    static DocumentKind documentKind(int code) {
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
