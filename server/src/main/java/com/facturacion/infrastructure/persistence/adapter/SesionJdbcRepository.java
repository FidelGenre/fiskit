package com.facturacion.infrastructure.persistence.adapter;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.out.SesionRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Sesiones del dashboard. / Dashboard sessions. */
@Repository
public class SesionJdbcRepository implements SesionRepository {

    private final JdbcClient jdbc;

    public SesionJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void crear(UUID usuarioId, byte[] hashToken, Instant expira) {
        // Limpieza oportunista: cada login borra las sesiones muertas de ese usuario
        // Opportunistic cleanup: each login deletes that user's dead sessions
        jdbc.sql("DELETE FROM user_sessions WHERE user_id = :usuario AND (expires_at < now() OR revoked_at IS NOT NULL)")
                .param("usuario", usuarioId)
                .update();
        jdbc.sql("INSERT INTO user_sessions (user_id, token_hash, expires_at) VALUES (:usuario, :hash, :expira)")
                .param("usuario", usuarioId)
                .param("hash", hashToken)
                .param("expira", expira.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<SesionPanel> buscarVigente(byte[] hashToken, Instant ahora) {
        return jdbc.sql("""
                        SELECT u.tenant_id, u.id
                        FROM user_sessions s
                        JOIN users u ON u.id = s.user_id
                        JOIN tenants t ON t.id = u.tenant_id
                        WHERE s.token_hash = :hash
                          AND s.revoked_at IS NULL
                          AND s.expires_at > :ahora
                          AND u.status = 'ACTIVE'
                          AND t.status = 'ACTIVE'
                        """)
                .param("hash", hashToken)
                .param("ahora", ahora.atOffset(ZoneOffset.UTC))
                .query((rs, fila) -> new SesionPanel(rs.getObject("tenant_id", UUID.class), rs.getObject("id", UUID.class)))
                .optional();
    }

    @Override
    public void revocarTodas(UUID usuarioId) {
        jdbc.sql("UPDATE user_sessions SET revoked_at = now() WHERE user_id = :usuario AND revoked_at IS NULL")
                .param("usuario", usuarioId)
                .update();
    }

    @Override
    public void revocar(byte[] hashToken) {
        jdbc.sql("UPDATE user_sessions SET revoked_at = now() WHERE token_hash = :hash AND revoked_at IS NULL")
                .param("hash", hashToken)
                .update();
    }
}
