package com.invoicing.infrastructure.email;

import com.invoicing.application.port.out.EmailOutboxPort;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Cola de emails en PostgreSQL (tabla email_outbox). / Email outbox in PostgreSQL.
 */
@Repository
public class EmailOutboxJdbcRepository implements EmailOutboxPort {

    private final JdbcClient jdbc;

    public EmailOutboxJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void enqueue(Email email) {
        jdbc.sql("INSERT INTO email_outbox (recipient, subject, body_text, body_html) VALUES (:recipient, :subject, :text, :html)")
                .param("recipient", email.recipient())
                .param("subject", email.subject())
                .param("text", email.text())
                .param("html", email.html())
                .update();
    }

    /**
     * Toma hasta {@code cantidad} emails listos para enviar y los reserva por {@code reserva}: otro
     * servidor no los toma mientras tanto (SKIP LOCKED). Si este servidor se cae antes de terminar,
     * vencida la reserva otro los reintenta.
     *
     * <p>Claims up to {@code cantidad} due emails for {@code reserva}; other servers skip them. If this
     * server dies mid-send, another retries them once the claim expires.
     */
    List<Pending> claim(int count, Duration lease) {
        return jdbc.sql("""
                        UPDATE email_outbox SET attempts = attempts + 1, next_attempt_at = now() + :lease * interval '1 second'
                        WHERE id IN (
                            SELECT id FROM email_outbox
                            WHERE status = 'PENDING' AND next_attempt_at <= now()
                            ORDER BY next_attempt_at
                            LIMIT :count
                            FOR UPDATE SKIP LOCKED)
                        RETURNING id, recipient, subject, body_text, body_html, attempts
                        """)
                .param("lease", lease.toSeconds())
                .param("count", count)
                .query((rs, row) -> new Pending(rs.getObject("id", UUID.class), new Email(rs.getString("recipient"),
                        rs.getString("subject"), rs.getString("body_text"), rs.getString("body_html")),
                        rs.getInt("attempts")))
                .list();
    }

    /** Borra el contenido: puede tener enlaces de un solo uso. / Deletes the body (single-use links). */
    void markSent(UUID id, String providerId) {
        jdbc.sql("""
                        UPDATE email_outbox SET status = 'SENT', sent_at = now(), provider_id = :provider,
                            body_text = NULL, body_html = NULL, last_error = NULL
                        WHERE id = :id
                        """)
                .param("provider", providerId)
                .param("id", id)
                .update();
    }

    void reschedule(UUID id, Instant nextAttempt, String error) {
        jdbc.sql("UPDATE email_outbox SET next_attempt_at = :next, last_error = :error WHERE id = :id")
                .param("next", nextAttempt.atOffset(ZoneOffset.UTC))
                .param("error", error)
                .param("id", id)
                .update();
    }

    void markFailed(UUID id, String error) {
        jdbc.sql("""
                        UPDATE email_outbox SET status = 'FAILED', last_error = :error, body_text = NULL, body_html = NULL
                        WHERE id = :id
                        """)
                .param("error", error)
                .param("id", id)
                .update();
    }

    /** Borra los emails ya resueltos (enviados o fallidos) anteriores a {@code antesDe}. */
    int deleteResolved(Instant before) {
        return jdbc.sql("DELETE FROM email_outbox WHERE status <> 'PENDING' AND created_at < :before")
                .param("before", before.atOffset(ZoneOffset.UTC))
                .update();
    }

    /** @param intento número de intento, contando este */
    record Pending(UUID id, Email email, int attempt) {
    }
}
