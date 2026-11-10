package com.invoicing.infrastructure.email;

import com.invoicing.application.port.out.EmailOutboxPort;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Email outbox in PostgreSQL (email_outbox table). */
@Repository
public class EmailOutboxJdbcRepository implements EmailOutboxPort {

    private final JdbcClient jdbc;

    public EmailOutboxJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void enqueue(Email email) {
        jdbc.sql("""
                        INSERT INTO email_outbox (recipient, subject, body_text, body_html, reply_to, attachment_name, attachment)
                        VALUES (:recipient, :subject, :text, :html, :replyTo, :attachmentName, :attachment)
                        """)
                .param("recipient", email.recipient())
                .param("subject", email.subject())
                .param("text", email.text())
                .param("html", email.html())
                .param("replyTo", email.replyTo())
                .param("attachmentName", email.attachment() == null ? null : email.attachment().fileName())
                .param("attachment", email.attachment() == null ? null : email.attachment().content())
                .update();
    }

    /**
     * Claims up to {@code count} emails ready to send and reserves them for {@code lease}: other servers
     * skip them meanwhile (SKIP LOCKED). If this server dies before finishing, another one retries them
     * once the lease expires.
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
                        RETURNING id, recipient, subject, body_text, body_html, reply_to, attachment_name, attachment, attempts
                        """)
                .param("lease", lease.toSeconds())
                .param("count", count)
                .query((rs, row) -> new Pending(rs.getObject("id", UUID.class), new Email(rs.getString("recipient"),
                        rs.getString("subject"), rs.getString("body_text"), rs.getString("body_html"),
                        rs.getString("reply_to"), rs.getString("attachment_name") == null ? null
                                : new EmailOutboxPort.Attachment(rs.getString("attachment_name"), rs.getBytes("attachment"))),
                        rs.getInt("attempts")))
                .list();
    }

    /** Deletes the body: it may contain single-use links. */
    void markSent(UUID id, String providerId) {
        jdbc.sql("""
                        UPDATE email_outbox SET status = 'SENT', sent_at = now(), provider_id = :provider,
                            body_text = NULL, body_html = NULL, attachment = NULL, last_error = NULL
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
                        UPDATE email_outbox SET status = 'FAILED', last_error = :error, body_text = NULL, body_html = NULL, attachment = NULL
                        WHERE id = :id
                        """)
                .param("error", error)
                .param("id", id)
                .update();
    }

    /** Deletes already resolved emails (sent or failed) older than {@code before}. */
    int deleteResolved(Instant before) {
        return jdbc.sql("DELETE FROM email_outbox WHERE status <> 'PENDING' AND created_at < :before")
                .param("before", before.atOffset(ZoneOffset.UTC))
                .update();
    }

    /** @param attempt attempt number, counting this one */
    record Pending(UUID id, Email email, int attempt) {
    }
}
