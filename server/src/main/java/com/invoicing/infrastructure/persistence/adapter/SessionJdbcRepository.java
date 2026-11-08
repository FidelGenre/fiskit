package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.out.SessionRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Sesiones del dashboard. / Dashboard sessions. */
@Repository
public class SessionJdbcRepository implements SessionRepository {

    private final JdbcClient jdbc;

    public SessionJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void create(UUID userId, byte[] hashToken, Instant expires) {
        // Limpieza oportunista: cada login borra las sesiones muertas de ese usuario
        // Opportunistic cleanup: each login deletes that user's dead sessions
        jdbc.sql("DELETE FROM user_sessions WHERE user_id = :user AND (expires_at < now() OR revoked_at IS NOT NULL)")
                .param("user", userId)
                .update();
        jdbc.sql("INSERT INTO user_sessions (user_id, token_hash, expires_at) VALUES (:user, :hash, :expires)")
                .param("user", userId)
                .param("hash", hashToken)
                .param("expires", expires.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<DashboardSession> findValid(byte[] hashToken, Instant now) {
        return jdbc.sql("""
                        SELECT u.tenant_id, u.id
                        FROM user_sessions s
                        JOIN users u ON u.id = s.user_id
                        JOIN tenants t ON t.id = u.tenant_id
                        WHERE s.token_hash = :hash
                          AND s.revoked_at IS NULL
                          AND s.expires_at > :now
                          AND u.status = 'ACTIVE'
                          AND t.status = 'ACTIVE'
                        """)
                .param("hash", hashToken)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new DashboardSession(rs.getObject("tenant_id", UUID.class), rs.getObject("id", UUID.class)))
                .optional();
    }

    @Override
    public void revokeAll(UUID userId) {
        jdbc.sql("UPDATE user_sessions SET revoked_at = now() WHERE user_id = :user AND revoked_at IS NULL")
                .param("user", userId)
                .update();
    }

    @Override
    public void revoke(byte[] hashToken) {
        jdbc.sql("UPDATE user_sessions SET revoked_at = now() WHERE token_hash = :hash AND revoked_at IS NULL")
                .param("hash", hashToken)
                .update();
    }
}
