package com.facturacion.infrastructure.email;

import com.facturacion.application.port.out.BandejaEmailPort;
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
public class BandejaEmailJdbcRepository implements BandejaEmailPort {

    private final JdbcClient jdbc;

    public BandejaEmailJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void encolar(Email email) {
        jdbc.sql("INSERT INTO email_outbox (recipient, subject, body_text, body_html) VALUES (:para, :asunto, :texto, :html)")
                .param("para", email.para())
                .param("asunto", email.asunto())
                .param("texto", email.texto())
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
    List<Pendiente> reclamar(int cantidad, Duration reserva) {
        return jdbc.sql("""
                        UPDATE email_outbox SET attempts = attempts + 1, next_attempt_at = now() + :reserva * interval '1 second'
                        WHERE id IN (
                            SELECT id FROM email_outbox
                            WHERE status = 'PENDING' AND next_attempt_at <= now()
                            ORDER BY next_attempt_at
                            LIMIT :cantidad
                            FOR UPDATE SKIP LOCKED)
                        RETURNING id, recipient, subject, body_text, body_html, attempts
                        """)
                .param("reserva", reserva.toSeconds())
                .param("cantidad", cantidad)
                .query((rs, fila) -> new Pendiente(rs.getObject("id", UUID.class), new Email(rs.getString("recipient"),
                        rs.getString("subject"), rs.getString("body_text"), rs.getString("body_html")),
                        rs.getInt("attempts")))
                .list();
    }

    /** Borra el contenido: puede tener enlaces de un solo uso. / Deletes the body (single-use links). */
    void marcarEnviado(UUID id, String idProveedor) {
        jdbc.sql("""
                        UPDATE email_outbox SET status = 'SENT', sent_at = now(), provider_id = :proveedor,
                            body_text = NULL, body_html = NULL, last_error = NULL
                        WHERE id = :id
                        """)
                .param("proveedor", idProveedor)
                .param("id", id)
                .update();
    }

    void reprogramar(UUID id, Instant proximoIntento, String error) {
        jdbc.sql("UPDATE email_outbox SET next_attempt_at = :proximo, last_error = :error WHERE id = :id")
                .param("proximo", proximoIntento.atOffset(ZoneOffset.UTC))
                .param("error", error)
                .param("id", id)
                .update();
    }

    void marcarFallido(UUID id, String error) {
        jdbc.sql("""
                        UPDATE email_outbox SET status = 'FAILED', last_error = :error, body_text = NULL, body_html = NULL
                        WHERE id = :id
                        """)
                .param("error", error)
                .param("id", id)
                .update();
    }

    /** Borra los emails ya resueltos (enviados o fallidos) anteriores a {@code antesDe}. */
    int borrarResueltos(Instant antesDe) {
        return jdbc.sql("DELETE FROM email_outbox WHERE status <> 'PENDING' AND created_at < :antes")
                .param("antes", antesDe.atOffset(ZoneOffset.UTC))
                .update();
    }

    /** @param intento número de intento, contando este */
    record Pendiente(UUID id, Email email, int intento) {
    }
}
