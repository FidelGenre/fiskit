package com.invoicing.infrastructure.persistence.adapter;

import static com.invoicing.infrastructure.persistence.adapter.DashboardJdbcRepository.CREDITED;
import static com.invoicing.infrastructure.persistence.adapter.DashboardJdbcRepository.DEBITED;
import static com.invoicing.infrastructure.persistence.adapter.DashboardJdbcRepository.ROW_SELECT;

import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceEvent;
import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceRow;
import com.invoicing.application.port.in.InvoiceBookUseCase.BillingOverview;
import com.invoicing.application.port.out.InvoiceBookRepository;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class InvoiceBookJdbcRepository implements InvoiceBookRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;

    public InvoiceBookJdbcRepository(TenantTransactions transactions, JdbcClient jdbc) {
        this.transactions = transactions;
        this.jdbc = jdbc;
    }

    @Override
    public Optional<InvoiceRow> invoice(UUID tenantId, Environment environment, UUID invoiceId) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql(ROW_SELECT + " AND i.id = :id")
                .param("environment", environment.name())
                .param("id", invoiceId)
                .query((rs, n) -> DashboardJdbcRepository.row(rs))
                .optional());
    }

    @Override
    public Optional<InvoiceRow> voucher(UUID tenantId, Environment environment, VoucherKind type, int pointOfSale,
            long number) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql(ROW_SELECT + """
                         AND i.voucher_type = :type AND i.point_of_sale = :pointOfSale AND i.voucher_number = :number
                         ORDER BY i.created_at DESC LIMIT 1
                        """)
                .param("environment", environment.name())
                .param("type", type.code())
                .param("pointOfSale", pointOfSale)
                .param("number", number)
                .query((rs, n) -> DashboardJdbcRepository.row(rs))
                .optional());
    }

    @Override
    public List<InvoiceRow> notesOf(UUID tenantId, Environment environment, UUID invoiceId) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql(ROW_SELECT + """
                         AND i.voucher_type IN (2, 3, 7, 8, 12, 13)
                         AND i.request_payload -> 'associatedVouchers' @> (
                             SELECT jsonb_build_array(jsonb_build_object(
                                 'type', CASE f.voucher_type WHEN 1 THEN 'INVOICE_A' WHEN 6 THEN 'INVOICE_B' ELSE 'INVOICE_C' END,
                                 'pointOfSale', f.point_of_sale, 'number', f.voucher_number))
                             FROM invoices f
                             WHERE f.id = :id AND f.voucher_type IN (1, 6, 11) AND f.voucher_number IS NOT NULL)
                         ORDER BY i.created_at, i.id
                        """)
                .param("environment", environment.name())
                .param("id", invoiceId)
                .query((rs, n) -> DashboardJdbcRepository.row(rs))
                .list());
    }

    @Override
    public List<InvoiceEvent> events(UUID tenantId, UUID invoiceId) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        SELECT l.id, l.invoice_id, l.created_at, l.event_type, l.previous_status, l.new_status,
                               l.authority_operation, l.error_code, l.error_message,
                               i.point_of_sale, i.voucher_type, i.voucher_number
                        FROM invoice_logs l JOIN invoices i ON i.id = l.invoice_id
                        WHERE l.invoice_id = :id
                        ORDER BY l.id
                        """)
                .param("id", invoiceId)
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

    @Override
    public BillingOverview billing(UUID tenantId, Environment environment, LocalDate monthStart, LocalDate today) {
        String sql = """
                WITH rows AS (
                    SELECT i.voucher_type, i.voucher_date, i.total_amount, i.receiver_doc_type, i.receiver_doc_number,
                           c.invoice_id IS NOT NULL AS followed, c.paid_at, c.due_date,
                           %s AS credited, %s AS debited
                    FROM invoices i
                    LEFT JOIN invoice_collections c ON c.invoice_id = i.id
                    WHERE i.environment = :environment AND i.status = 'AUTHORIZED'
                ), owed AS (
                    SELECT *, total_amount - credited + debited AS still_owed FROM rows
                )
                SELECT
                    coalesce(sum(CASE WHEN voucher_type IN (3, 8, 13) THEN -total_amount ELSE total_amount END)
                        FILTER (WHERE voucher_date >= :monthStart), 0) AS month_amount,
                    count(*) FILTER (WHERE voucher_type IN (1, 6, 11) AND voucher_date >= :monthStart) AS month_invoices,
                    count(*) FILTER (WHERE followed AND paid_at IS NULL AND still_owed > 0) AS unpaid,
                    coalesce(sum(still_owed) FILTER (WHERE followed AND paid_at IS NULL AND still_owed > 0), 0)
                        AS unpaid_amount,
                    count(*) FILTER (WHERE followed AND paid_at IS NULL AND still_owed > 0 AND due_date < :today)
                        AS overdue,
                    coalesce(sum(still_owed) FILTER (WHERE followed AND paid_at IS NULL AND still_owed > 0
                        AND due_date < :today), 0) AS overdue_amount,
                    count(DISTINCT (receiver_doc_type, receiver_doc_number)) FILTER (WHERE receiver_doc_type <> 99
                        AND receiver_doc_number > 0 AND voucher_type IN (1, 6, 11)) AS customers
                FROM owed
                """.formatted(CREDITED, DEBITED);
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql(sql)
                .param("environment", environment.name())
                .param("monthStart", monthStart)
                .param("today", today)
                .query((rs, row) -> new BillingOverview(monthStart, rs.getBigDecimal("month_amount"),
                        rs.getLong("month_invoices"), rs.getLong("unpaid"), rs.getBigDecimal("unpaid_amount"),
                        rs.getLong("overdue"), rs.getBigDecimal("overdue_amount"), rs.getLong("customers")))
                .single());
    }

    @Override
    public void saveCustomer(UUID tenantId, Environment environment, DocumentKind documentType, long documentNumber,
            String name, String email, String address) {
        transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        INSERT INTO customer_overrides (tenant_id, environment, document_type, document_number,
                            name, email, address)
                        VALUES (:tenantId, :environment, :type, :number, :name, :email, :address)
                        ON CONFLICT (tenant_id, environment, document_type, document_number) DO UPDATE
                            SET name = EXCLUDED.name, email = EXCLUDED.email, address = EXCLUDED.address,
                                updated_at = now()
                        """)
                .param("tenantId", tenantId)
                .param("environment", environment.name())
                .param("type", documentType.code())
                .param("number", documentNumber)
                .param("name", name)
                .param("email", email)
                .param("address", address)
                .update());
    }

    @Override
    public Optional<String> customerEmail(UUID tenantId, Environment environment, DocumentKind documentType,
            long documentNumber) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        SELECT email FROM customer_overrides
                        WHERE environment = :environment AND document_type = :type AND document_number = :number
                          AND email IS NOT NULL
                        """)
                .param("environment", environment.name())
                .param("type", documentType.code())
                .param("number", documentNumber)
                .query(String.class)
                .optional());
    }
}
