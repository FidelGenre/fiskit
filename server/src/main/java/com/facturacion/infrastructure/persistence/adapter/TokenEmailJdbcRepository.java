package com.facturacion.infrastructure.persistence.adapter;

import com.facturacion.application.port.out.TokenEmailRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Enlaces de un solo uso de los emails. / Single-use email links. */
@Repository
public class TokenEmailJdbcRepository implements TokenEmailRepository {

    private final JdbcClient jdbc;

    public TokenEmailJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void crear(UUID usuarioId, Proposito proposito, byte[] hashToken, Instant expira) {
        // Solo vale el último enlace pedido; también se borran los viejos para que la tabla no crezca
        // Only the latest link is valid; old ones are deleted so the table does not grow
        jdbc.sql("DELETE FROM email_tokens WHERE user_id = :usuario AND purpose = :proposito")
                .param("usuario", usuarioId)
                .param("proposito", codigo(proposito))
                .update();
        jdbc.sql("""
                        INSERT INTO email_tokens (user_id, purpose, token_hash, expires_at)
                        VALUES (:usuario, :proposito, :hash, :expira)
                        """)
                .param("usuario", usuarioId)
                .param("proposito", codigo(proposito))
                .param("hash", hashToken)
                .param("expira", expira.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<UUID> consumir(Proposito proposito, byte[] hashToken, Instant ahora) {
        // Una sola sentencia: dos pedidos con el mismo token no pueden usarlo los dos
        // A single statement: two requests with the same token cannot both use it
        return jdbc.sql("""
                        UPDATE email_tokens SET used_at = now()
                        WHERE token_hash = :hash AND purpose = :proposito AND used_at IS NULL AND expires_at > :ahora
                        RETURNING user_id
                        """)
                .param("hash", hashToken)
                .param("proposito", codigo(proposito))
                .param("ahora", ahora.atOffset(ZoneOffset.UTC))
                .query(UUID.class)
                .optional();
    }

    private static String codigo(Proposito proposito) {
        return switch (proposito) {
            case VERIFICAR_EMAIL -> "VERIFY_EMAIL";
            case RESTABLECER_CONTRASENIA -> "RESET_PASSWORD";
        };
    }
}
