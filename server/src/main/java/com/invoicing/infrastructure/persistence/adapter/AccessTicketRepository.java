package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.AuthorityAuthenticationException.Reason;
import com.invoicing.domain.certificate.AuthorityService;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Persistencia de tickets y bloqueos de WSAA. Debe usarse dentro de
 * {@code TenantTransactions}: Row Level Security filtra por el tenant de la transacción.
 */
@Repository
public class AccessTicketRepository {

    private final JdbcClient jdbc;

    public AccessTicketRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<EncryptedTicket> find(UUID credentialId, AuthorityService service) {
        return jdbc.sql("""
                        SELECT token_ciphertext, sign_ciphertext, generated_at, expires_at
                        FROM access_tickets
                        WHERE credential_id = :credentialId AND service = :service
                        """)
                .param("credentialId", credentialId)
                .param("service", service.code())
                .query((rs, row) -> new EncryptedTicket(
                        rs.getBytes("token_ciphertext"),
                        rs.getBytes("sign_ciphertext"),
                        rs.getObject("generated_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("expires_at", OffsetDateTime.class).toInstant()))
                .optional();
    }

    public void save(UUID tenantId, UUID credentialId, AuthorityService service, EncryptedTicket ticket) {
        jdbc.sql("""
                        INSERT INTO access_tickets
                            (tenant_id, credential_id, service, token_ciphertext, sign_ciphertext,
                             generated_at, expires_at)
                        VALUES (:tenantId, :credentialId, :service, :token, :sign, :generatedAt, :expiresAt)
                        ON CONFLICT (credential_id, service) DO UPDATE SET
                            token_ciphertext = EXCLUDED.token_ciphertext,
                            sign_ciphertext  = EXCLUDED.sign_ciphertext,
                            generated_at     = EXCLUDED.generated_at,
                            expires_at       = EXCLUDED.expires_at
                        """)
                .param("tenantId", tenantId)
                .param("credentialId", credentialId)
                .param("service", service.code())
                .param("token", ticket.token())
                .param("sign", ticket.sign())
                .param("generatedAt", utc(ticket.generatedAt()))
                .param("expiresAt", utc(ticket.expiresAt()))
                .update();
    }

    /**
     * Toma, sin esperar, un lock que coordina a todas las instancias y se libera con la transacción.
     *
     * @return false si otra transacción está renovando el mismo ticket
     */
    public boolean tryLockRenewal(UUID credentialId, AuthorityService service) {
        return jdbc.sql("SELECT pg_try_advisory_xact_lock(hashtextextended(:key, 0))")
                .param("key", credentialId + ":" + service.code())
                .query(Boolean.class)
                .single();
    }

    public Optional<WsaaBackoff> findBackoff(UUID credentialId, AuthorityService service) {
        return jdbc.sql("""
                        SELECT blocked_until, reason, error_code
                        FROM wsaa_backoffs
                        WHERE credential_id = :credentialId AND service = :service
                        """)
                .param("credentialId", credentialId)
                .param("service", service.code())
                .query((rs, row) -> new WsaaBackoff(
                        rs.getObject("blocked_until", OffsetDateTime.class).toInstant(),
                        Reason.valueOf(rs.getString("reason")),
                        rs.getString("error_code")))
                .optional();
    }

    public void saveBackoff(UUID tenantId, UUID credentialId, AuthorityService service, WsaaBackoff backoff) {
        jdbc.sql("""
                        INSERT INTO wsaa_backoffs
                            (tenant_id, credential_id, service, blocked_until, reason, error_code)
                        VALUES (:tenantId, :credentialId, :service, :until, :reason, :code)
                        ON CONFLICT (credential_id, service) DO UPDATE SET
                            blocked_until = EXCLUDED.blocked_until,
                            reason        = EXCLUDED.reason,
                            error_code    = EXCLUDED.error_code
                        """)
                .param("tenantId", tenantId)
                .param("credentialId", credentialId)
                .param("service", service.code())
                .param("until", utc(backoff.until()))
                .param("reason", backoff.reason().name())
                .param("code", backoff.authorityCode())
                .update();
    }

    public void deleteBackoff(UUID credentialId, AuthorityService service) {
        jdbc.sql("DELETE FROM wsaa_backoffs WHERE credential_id = :credentialId AND service = :service")
                .param("credentialId", credentialId)
                .param("service", service.code())
                .update();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    public record EncryptedTicket(byte[] token, byte[] sign, Instant generatedAt, Instant expiresAt) {
    }

    public record WsaaBackoff(Instant until, Reason reason, String authorityCode) {
    }
}
