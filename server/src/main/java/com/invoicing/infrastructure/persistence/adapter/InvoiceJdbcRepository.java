package com.invoicing.infrastructure.persistence.adapter;

import static com.invoicing.domain.invoice.InvoiceStatus.AUTHORIZED;
import static com.invoicing.domain.invoice.InvoiceStatus.FAILED;
import static com.invoicing.domain.invoice.InvoiceStatus.PENDING;
import static com.invoicing.domain.invoice.InvoiceStatus.PROCESSING;
import static com.invoicing.domain.invoice.InvoiceStatus.RECONCILING;
import static com.invoicing.domain.invoice.InvoiceStatus.REJECTED;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.IdempotencyConflictException;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.PrintDetails;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import com.invoicing.infrastructure.webhook.WebhookEvents;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Persistence of invoices and invoice_logs. Each operation commits its own transaction. */
@Repository
public class InvoiceJdbcRepository implements InvoiceRepository {

    private static final TypeReference<List<AuthorityMessage>> MESSAGES = new TypeReference<>() {
    };
    private static final String COLUMNS = """
            id, status, point_of_sale, voucher_type, voucher_number, cae, cae_due_date,
            authority_observations::text AS observations, authority_errors::text AS errors
            """;

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;
    private final JsonMapper json;

    public InvoiceJdbcRepository(TenantTransactions transactions, JdbcClient jdbc, JsonMapper json) {
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public Invoice register(TenantContext context, UUID credentialId, String idempotencyKey, InvoiceData data) {
        String payload = json.writeValueAsString(data);
        byte[] hash = sha256(payload);
        return transactions.executeInNewTransaction(context.tenantId(), () -> {
            Optional<UUID> next = insert(context, credentialId, idempotencyKey, data, payload, hash);
            if (next.isPresent()) {
                registerEvent(context.tenantId(), next.get(), "CREATED", null, PENDING, null, null, null);
                return read(next.get());
            }
            if (idempotencyKey == null) {
                throw new IllegalStateException("Credential " + credentialId + " does not exist for the tenant");
            }
            return existingByKey(context, idempotencyKey, hash);
        });
    }

    private Optional<UUID> insert(TenantContext context, UUID credentialId, String idempotencyKey,
            InvoiceData data, String payload, byte[] hash) {
        // The issuer CUIT hash comes from the credential, which never leaves the database decrypted
        return jdbc.sql("""
                        INSERT INTO invoices (tenant_id, credential_id, environment, issuer_cuit_hash,
                            idempotency_key, request_hash, point_of_sale, voucher_type, voucher_date, concept,
                            receiver_doc_type, receiver_doc_number, receiver_vat_condition_id, currency_id,
                            exchange_rate, total_amount, request_payload)
                        SELECT c.tenant_id, c.id, :environment, c.cuit_hash, :key, :hash, :pointOfSale, :type, :date,
                            :concept, :docType, :docNumber, :vatCondition, :currency, :exchangeRate, :total,
                            CAST(:payload AS jsonb)
                        FROM credentials c
                        WHERE c.id = :credentialId AND c.tenant_id = :tenantId
                        ON CONFLICT (tenant_id, environment, idempotency_key) DO NOTHING
                        RETURNING id
                        """)
                .param("environment", context.environment().name())
                .param("key", idempotencyKey)
                .param("hash", hash)
                .param("pointOfSale", data.pointOfSale())
                .param("type", data.type().code())
                .param("date", data.date())
                .param("concept", data.concept().code())
                .param("docType", data.receiver().documentType().code())
                .param("docNumber", data.receiver().documentNumber())
                .param("vatCondition", data.receiver().vatConditionId())
                .param("currency", data.currency().code())
                .param("exchangeRate", data.currency().exchangeRate())
                .param("total", data.amounts().total())
                .param("payload", payload)
                .param("credentialId", credentialId)
                .param("tenantId", context.tenantId())
                .query(UUID.class)
                .optional();
    }

    private Invoice existingByKey(TenantContext context, String idempotencyKey, byte[] hash) {
        record Existing(UUID id, byte[] hash) {
        }
        Existing existing = jdbc.sql("""
                        SELECT id, request_hash FROM invoices
                        WHERE tenant_id = :tenantId AND environment = :environment AND idempotency_key = :key
                        """)
                .param("tenantId", context.tenantId())
                .param("environment", context.environment().name())
                .param("key", idempotencyKey)
                .query((rs, row) -> new Existing(rs.getObject("id", UUID.class), rs.getBytes("request_hash")))
                .single();
        if (!Arrays.equals(existing.hash(), hash)) {
            throw new IdempotencyConflictException(idempotencyKey);
        }
        return read(existing.id());
    }

    @Override
    public Optional<Invoice> findByIdempotencyKey(TenantContext context, String idempotencyKey) {
        return transactions.executeInNewTransaction(context.tenantId(), () -> jdbc
                .sql("SELECT " + COLUMNS + " FROM invoices WHERE environment = :environment AND idempotency_key = :key")
                .param("environment", context.environment().name())
                .param("key", idempotencyKey)
                .query(this::map)
                .optional());
    }

    @Override
    public Invoice get(UUID tenantId, UUID invoiceId) {
        return transactions.executeInNewTransaction(tenantId, () -> read(invoiceId));
    }

    @Override
    public Optional<Invoice> find(TenantContext context, UUID invoiceId) {
        return transactions.executeInNewTransaction(context.tenantId(), () -> jdbc
                .sql("SELECT " + COLUMNS + " FROM invoices WHERE id = :id AND environment = :environment")
                .param("id", invoiceId)
                .param("environment", context.environment().name())
                .query(this::map)
                .optional());
    }

    @Override
    public void saveDetails(UUID tenantId, UUID invoiceId, PrintDetails details) {
        if (details == null || details.blank()) {
            return;
        }
        transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        UPDATE invoices SET document_details = CAST(:details AS jsonb)
                        WHERE id = :id AND document_details IS NULL
                        """)
                .param("details", json.writeValueAsString(details))
                .param("id", invoiceId)
                .update());
    }

    @Override
    public void recordEmail(UUID tenantId, UUID invoiceId, String recipient) {
        transactions.executeInNewTransaction(tenantId, () -> {
            registerEvent(tenantId, invoiceId, "EMAIL_QUEUED", null, null, null, null, recipient);
            return null;
        });
    }

    @Override
    public int emailsSent(UUID tenantId, UUID invoiceId) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc
                .sql("SELECT count(*) FROM invoice_logs WHERE invoice_id = :id AND event_type = 'EMAIL_QUEUED'")
                .param("id", invoiceId)
                .query(Integer.class)
                .single());
    }

    @Override
    public Optional<StoredInvoice> findStored(TenantContext context, UUID invoiceId) {
        return transactions.executeInNewTransaction(context.tenantId(), () -> jdbc
                .sql("SELECT " + COLUMNS + """
                        , credential_id, request_payload::text AS payload, document_details::text AS details
                        FROM invoices WHERE id = :id AND environment = :environment
                        """)
                .param("id", invoiceId)
                .param("environment", context.environment().name())
                .query((rs, row) -> {
                    String details = rs.getString("details");
                    return new StoredInvoice(map(rs, row), rs.getObject("credential_id", UUID.class),
                            json.readValue(rs.getString("payload"), InvoiceData.class),
                            details == null ? null : json.readValue(details, PrintDetails.class));
                })
                .optional());
    }

    @Override
    public Invoice assignNumber(UUID tenantId, UUID invoiceId, long number) {
        return transition(tenantId, invoiceId, Set.of(PENDING), PROCESSING,
                "voucher_number = :number", parameters("number", number),
                "FECAESolicitar", null, "Number assigned: " + number);
    }

    @Override
    public Invoice registerAuthorization(UUID tenantId, UUID invoiceId, long number, String cae,
            LocalDate caeDueDate, List<AuthorityMessage> observations) {
        return transition(tenantId, invoiceId, Set.of(PROCESSING, RECONCILING), AUTHORIZED, """
                        voucher_number = :number, cae = :cae, cae_due_date = :dueDate, authority_result = 'A',
                        authority_errors = NULL, authority_observations = CAST(:observations AS jsonb)
                        """,
                parameters("number", number, "cae", cae, "dueDate", caeDueDate,
                        "observations", aJson(observations)),
                "FECAESolicitar", null, "CAE " + cae);
    }

    @Override
    public Invoice registerRejection(UUID tenantId, UUID invoiceId, List<AuthorityMessage> errors,
            List<AuthorityMessage> observations) {
        String code = errors.isEmpty() ? null : Integer.toString(errors.getFirst().code());
        return transition(tenantId, invoiceId, Set.of(PROCESSING), REJECTED, """
                        voucher_number = NULL, authority_result = 'R',
                        authority_errors = CAST(:errors AS jsonb), authority_observations = CAST(:observations AS jsonb)
                        """,
                parameters("errors", aJson(errors), "observations", aJson(observations)),
                "FECAESolicitar", code, summary(errors.isEmpty() ? observations : errors));
    }

    @Override
    public Invoice markForReconciliation(UUID tenantId, UUID invoiceId, String reason) {
        return transition(tenantId, invoiceId, Set.of(PROCESSING), RECONCILING, null, parameters(),
                "FECAESolicitar", null, reason);
    }

    @Override
    public Invoice releaseNumber(UUID tenantId, UUID invoiceId, String reason) {
        return transition(tenantId, invoiceId, Set.of(PROCESSING, RECONCILING), PENDING,
                "voucher_number = NULL", parameters(), null, null, reason);
    }

    /** Like Map.of, but allows null values, which are stored as NULL. */
    private static Map<String, Object> parameters(Object... keyValue) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < keyValue.length; i += 2) {
            map.put((String) keyValue[i], keyValue[i + 1]);
        }
        return map;
    }

    @Override
    public void registerFailure(UUID tenantId, UUID invoiceId, String authorityOperation, String code, String message) {
        transactions.executeInNewTransaction(tenantId, () -> {
            registerEvent(tenantId, invoiceId, "AUTHORITY_ERROR", null, null, authorityOperation, code, message);
            return null;
        });
    }

    /**
     * Walks the active tenants and searches each one with its own Row Level Security context. The
     * per-tenant query uses the partial index idx_invoices_unfinished.
     *
     * <p>Scales well up to thousands of tenants. With many more, a database role dedicated to internal
     * tasks (with BYPASSRLS) running a single global query would be better.
     */
    @Override
    public List<InvoiceToReconcile> findToReconcile(Instant before, int limit) {
        List<UUID> tenants = jdbc.sql("SELECT id FROM tenants WHERE status = 'ACTIVE' ORDER BY id")
                .query(UUID.class)
                .list();
        List<InvoiceToReconcile> found = new ArrayList<>();
        for (UUID tenantId : tenants) {
            int remaining = limit - found.size();
            if (remaining <= 0) {
                break;
            }
            found.addAll(transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                            SELECT tenant_id, id, environment, point_of_sale, voucher_type, receiver_doc_type,
                                   receiver_doc_number, voucher_date, total_amount
                            FROM invoices
                            WHERE status IN ('PROCESSING', 'RECONCILING') AND updated_at < :before
                            ORDER BY updated_at
                            LIMIT :remaining
                            """)
                    .param("before", before.atOffset(ZoneOffset.UTC))
                    .param("remaining", remaining)
                    .query((rs, row) -> new InvoiceToReconcile(
                            rs.getObject("tenant_id", UUID.class),
                            rs.getObject("id", UUID.class),
                            Environment.valueOf(rs.getString("environment")),
                            rs.getInt("point_of_sale"),
                            VoucherKind.fromCode(rs.getInt("voucher_type")),
                            rs.getInt("receiver_doc_type"),
                            rs.getLong("receiver_doc_number"),
                            rs.getObject("voucher_date", LocalDate.class),
                            rs.getBigDecimal("total_amount")))
                    .list()));
        }
        return found;
    }

    private Invoice transition(UUID tenantId, UUID invoiceId, Set<InvoiceStatus> allowed, InvoiceStatus next,
            String assignments, Map<String, ?> parameters, String authorityOperation, String code, String message) {
        return transactions.executeInNewTransaction(tenantId, () -> {
            InvoiceStatus previous = jdbc.sql("SELECT status FROM invoices WHERE id = :id FOR UPDATE")
                    .param("id", invoiceId)
                    .query((rs, row) -> InvoiceStatus.valueOf(rs.getString("status")))
                    .single();
            if (!allowed.contains(previous)) {
                throw new IllegalStateException(
                        "Transition not allowed for invoice " + invoiceId + ": " + previous + " to " + next);
            }
            String sets = assignments == null ? "" : ", " + assignments;
            jdbc.sql("UPDATE invoices SET status = :status" + sets + " WHERE id = :id")
                    .params(parameters)
                    .param("status", next.name())
                    .param("id", invoiceId)
                    .update();
            registerEvent(tenantId, invoiceId, "STATUS_CHANGED", previous, next, authorityOperation, code, message);
            Invoice changed = read(invoiceId);
            WebhookEvents.typeFor(next).ifPresent(type -> enqueueWebhook(tenantId, changed, type));
            return changed;
        });
    }

    /**
     * Queues the event for the company's endpoint, if it has one, in the same transaction as the change:
     * the event is never lost nor sent for a change that did not happen.
     */
    private void enqueueWebhook(UUID tenantId, Invoice invoice, String type) {
        String environment = jdbc.sql("SELECT environment FROM invoices WHERE id = :id")
                .param("id", invoice.id())
                .query(String.class)
                .single();
        UUID eventId = UUID.randomUUID();
        jdbc.sql("""
                        INSERT INTO webhook_deliveries (id, tenant_id, environment, event_type, invoice_id, url, secret, payload)
                        SELECT :id, e.tenant_id, e.environment, :type, :invoiceId, e.url, e.secret, :payload
                        FROM webhook_endpoints e
                        WHERE e.tenant_id = :tenantId AND e.environment = :environment AND e.enabled
                        """)
                .param("id", eventId)
                .param("type", type)
                .param("invoiceId", invoice.id())
                .param("payload", WebhookEvents.invoicePayload(json, eventId, type, Instant.now(),
                        Environment.LIVE.name().equals(environment), invoice))
                .param("tenantId", tenantId)
                .param("environment", environment)
                .update();
    }

    @Override
    public void scheduleRetry(UUID tenantId, UUID invoiceId, Instant at) {
        transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        UPDATE invoices SET retry_at = :at, retry_count = retry_count + 1
                        WHERE id = :id AND status = 'PENDING' AND idempotency_key IS NOT NULL
                        """)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("id", invoiceId)
                .update());
    }

    @Override
    public Invoice markFailed(UUID tenantId, UUID invoiceId, String reason) {
        return transition(tenantId, invoiceId, Set.of(PENDING), FAILED, "retry_at = NULL", parameters(),
                null, null, reason);
    }

    /** Walks the active tenants like {@link #findToReconcile}, using the partial index idx_invoices_retry. */
    @Override
    public List<DueRetry> findDueRetries(Instant now, int limit) {
        List<UUID> tenants = jdbc.sql("SELECT id FROM tenants WHERE status = 'ACTIVE' ORDER BY id")
                .query(UUID.class)
                .list();
        List<DueRetry> found = new ArrayList<>();
        for (UUID tenantId : tenants) {
            int remaining = limit - found.size();
            if (remaining <= 0) {
                break;
            }
            found.addAll(transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                            SELECT id, environment, retry_count, created_at FROM invoices
                            WHERE status = 'PENDING' AND retry_at IS NOT NULL AND retry_at <= :now
                            ORDER BY retry_at
                            LIMIT :remaining
                            """)
                    .param("now", now.atOffset(ZoneOffset.UTC))
                    .param("remaining", remaining)
                    .query((rs, row) -> new DueRetry(tenantId, rs.getObject("id", UUID.class),
                            Environment.valueOf(rs.getString("environment")), rs.getInt("retry_count"),
                            rs.getObject("created_at", java.time.OffsetDateTime.class).toInstant()))
                    .list()));
        }
        return found;
    }

    private void registerEvent(UUID tenantId, UUID invoiceId, String type, InvoiceStatus previous,
            InvoiceStatus next, String authorityOperation, String code, String message) {
        jdbc.sql("""
                        INSERT INTO invoice_logs (tenant_id, invoice_id, event_type, previous_status, new_status,
                            authority_operation, error_code, error_message)
                        VALUES (:tenantId, :invoiceId, :type, :previous, :next, :operation, :code, :message)
                        """)
                .param("tenantId", tenantId)
                .param("invoiceId", invoiceId)
                .param("type", type)
                .param("previous", previous == null ? null : previous.name())
                .param("next", next == null ? null : next.name())
                .param("operation", authorityOperation)
                .param("code", code)
                .param("message", message)
                .update();
    }

    private Invoice read(UUID invoiceId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM invoices WHERE id = :id")
                .param("id", invoiceId)
                .query(this::map)
                .single();
    }

    private Invoice map(ResultSet rs, int row) throws SQLException {
        return new Invoice(
                rs.getObject("id", UUID.class),
                InvoiceStatus.valueOf(rs.getString("status")),
                rs.getInt("point_of_sale"),
                VoucherKind.fromCode(rs.getInt("voucher_type")),
                rs.getObject("voucher_number", Long.class),
                rs.getString("cae"),
                rs.getObject("cae_due_date", LocalDate.class),
                fromJson(rs.getString("observations")),
                fromJson(rs.getString("errors")));
    }

    private String aJson(List<AuthorityMessage> messages) {
        return messages.isEmpty() ? null : json.writeValueAsString(messages);
    }

    private List<AuthorityMessage> fromJson(String value) {
        return value == null ? List.of() : json.readValue(value, MESSAGES);
    }

    private static String summary(List<AuthorityMessage> messages) {
        return messages.stream().map(m -> m.code() + ": " + m.message()).reduce((a, b) -> a + " | " + b).orElse(null);
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
