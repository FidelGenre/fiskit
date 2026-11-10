package com.invoicing.infrastructure.webhook;

import com.invoicing.application.port.in.ManageWebhooksUseCase.Delivery;
import com.invoicing.application.port.in.ManageWebhooksUseCase.Endpoint;
import com.invoicing.application.port.out.WebhookRepository;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/**
 * Endpoints (webhook_endpoints, with Row Level Security) and the delivery outbox (webhook_deliveries,
 * read by the sender across tenants, so every query of the dashboard filters by tenant explicitly).
 */
@Repository
public class WebhookJdbcRepository implements WebhookRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;
    private final JsonMapper json;

    public WebhookJdbcRepository(TenantTransactions transactions, JdbcClient jdbc, JsonMapper json) {
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public Optional<Endpoint> find(UUID tenantId, Environment environment) {
        return transactions.executeInNewTransaction(tenantId, () -> read(environment));
    }

    @Override
    public Endpoint save(UUID tenantId, Environment environment, String url) {
        return transactions.executeInNewTransaction(tenantId, () -> {
            jdbc.sql("""
                            INSERT INTO webhook_endpoints (tenant_id, environment, url, secret)
                            VALUES (:tenantId, :environment, :url, :secret)
                            ON CONFLICT (tenant_id, environment) DO UPDATE SET url = EXCLUDED.url, updated_at = now()
                            """)
                    .param("tenantId", tenantId)
                    .param("environment", environment.name())
                    .param("url", url)
                    .param("secret", WebhookEvents.newSecret())
                    .update();
            return read(environment).orElseThrow();
        });
    }

    @Override
    public Endpoint rotateSecret(UUID tenantId, Environment environment) {
        return transactions.executeInNewTransaction(tenantId, () -> {
            jdbc.sql("UPDATE webhook_endpoints SET secret = :secret, updated_at = now() WHERE environment = :environment")
                    .param("secret", WebhookEvents.newSecret())
                    .param("environment", environment.name())
                    .update();
            return read(environment).orElseThrow();
        });
    }

    @Override
    public void delete(UUID tenantId, Environment environment) {
        transactions.executeInNewTransaction(tenantId, () -> jdbc
                .sql("DELETE FROM webhook_endpoints WHERE environment = :environment")
                .param("environment", environment.name())
                .update());
    }

    @Override
    public boolean enqueueTest(UUID tenantId, Environment environment) {
        UUID id = UUID.randomUUID();
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        INSERT INTO webhook_deliveries (id, tenant_id, environment, event_type, url, secret, payload)
                        SELECT :id, tenant_id, environment, :type, url, secret, :payload
                        FROM webhook_endpoints WHERE environment = :environment
                        """)
                .param("id", id)
                .param("type", WebhookEvents.TEST_EVENT)
                .param("payload", WebhookEvents.testPayload(json, id, Instant.now(), environment == Environment.LIVE))
                .param("environment", environment.name())
                .update()) > 0;
    }

    @Override
    public List<Delivery> deliveries(UUID tenantId, Environment environment, int limit) {
        return jdbc.sql("""
                        SELECT id, event_type, invoice_id, status, attempts, last_status_code, last_error,
                            created_at, delivered_at
                        FROM webhook_deliveries
                        WHERE tenant_id = :tenantId AND environment = :environment
                        ORDER BY created_at DESC
                        LIMIT :limit
                        """)
                .param("tenantId", tenantId)
                .param("environment", environment.name())
                .param("limit", limit)
                .query((rs, row) -> new Delivery(
                        rs.getObject("id", UUID.class),
                        rs.getString("event_type"),
                        rs.getObject("invoice_id", UUID.class),
                        rs.getString("status"),
                        rs.getInt("attempts"),
                        rs.getObject("last_status_code", Integer.class),
                        rs.getString("last_error"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        Optional.ofNullable(rs.getObject("delivered_at", OffsetDateTime.class))
                                .map(OffsetDateTime::toInstant).orElse(null)))
                .list();
    }

    private Optional<Endpoint> read(Environment environment) {
        return jdbc.sql("SELECT url, secret, created_at FROM webhook_endpoints WHERE environment = :environment")
                .param("environment", environment.name())
                .query((rs, row) -> new Endpoint(rs.getString("url"), rs.getString("secret"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .optional();
    }

    // ---- Used by the sender ----

    /** Claims deliveries ready to send and reserves them for {@code lease}, like the email outbox. */
    List<Pending> claim(int count, Duration lease) {
        return jdbc.sql("""
                        UPDATE webhook_deliveries SET attempts = attempts + 1,
                            next_attempt_at = now() + :lease * interval '1 second'
                        WHERE id IN (
                            SELECT id FROM webhook_deliveries
                            WHERE status = 'PENDING' AND next_attempt_at <= now()
                            ORDER BY next_attempt_at
                            LIMIT :count
                            FOR UPDATE SKIP LOCKED)
                        RETURNING id, url, secret, payload, attempts
                        """)
                .param("lease", lease.toSeconds())
                .param("count", count)
                .query((rs, row) -> new Pending(rs.getObject("id", UUID.class), rs.getString("url"),
                        rs.getString("secret"), rs.getString("payload"), rs.getInt("attempts")))
                .list();
    }

    void markDelivered(UUID id, int statusCode) {
        jdbc.sql("""
                        UPDATE webhook_deliveries SET status = 'DELIVERED', delivered_at = now(),
                            last_status_code = :code, last_error = NULL
                        WHERE id = :id
                        """)
                .param("code", statusCode)
                .param("id", id)
                .update();
    }

    void reschedule(UUID id, Instant next, Integer statusCode, String error) {
        jdbc.sql("""
                        UPDATE webhook_deliveries SET next_attempt_at = :next, last_status_code = :code, last_error = :error
                        WHERE id = :id
                        """)
                .param("next", next.atOffset(ZoneOffset.UTC))
                .param("code", statusCode)
                .param("error", error)
                .param("id", id)
                .update();
    }

    void markFailed(UUID id, Integer statusCode, String error) {
        jdbc.sql("""
                        UPDATE webhook_deliveries SET status = 'FAILED', last_status_code = :code, last_error = :error
                        WHERE id = :id
                        """)
                .param("code", statusCode)
                .param("error", error)
                .param("id", id)
                .update();
    }

    int deleteOlderThan(Instant before) {
        return jdbc.sql("DELETE FROM webhook_deliveries WHERE status <> 'PENDING' AND created_at < :before")
                .param("before", before.atOffset(ZoneOffset.UTC))
                .update();
    }

    /** @param attempt attempt number, counting this one */
    record Pending(UUID id, String url, String secret, String payload, int attempt) {
    }
}
