package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.EmailTokenRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Enlaces de un solo uso de los emails. / Single-use email links. */
@Repository
public class EmailTokenJdbcRepository implements EmailTokenRepository {

    private final JdbcClient jdbc;

    public EmailTokenJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void create(UUID userId, Purpose purpose, byte[] hashToken, Instant expires) {
        // Solo vale el último enlace pedido; también se borran los viejos para que la tabla no crezca
        // Only the latest link is valid; old ones are deleted so the table does not grow
        jdbc.sql("DELETE FROM email_tokens WHERE user_id = :user AND purpose = :purpose")
                .param("user", userId)
                .param("purpose", code(purpose))
                .update();
        jdbc.sql("""
                        INSERT INTO email_tokens (user_id, purpose, token_hash, expires_at)
                        VALUES (:user, :purpose, :hash, :expires)
                        """)
                .param("user", userId)
                .param("purpose", code(purpose))
                .param("hash", hashToken)
                .param("expires", expires.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<UUID> consume(Purpose purpose, byte[] hashToken, Instant now) {
        // Una sola sentencia: dos pedidos con el mismo token no pueden usarlo los dos
        // A single statement: two requests with the same token cannot both use it
        return jdbc.sql("""
                        UPDATE email_tokens SET used_at = now()
                        WHERE token_hash = :hash AND purpose = :purpose AND used_at IS NULL AND expires_at > :now
                        RETURNING user_id
                        """)
                .param("hash", hashToken)
                .param("purpose", code(purpose))
                .param("now", now.atOffset(ZoneOffset.UTC))
                .query(UUID.class)
                .optional();
    }

    private static String code(Purpose purpose) {
        return switch (purpose) {
            case VERIFY_EMAIL -> "VERIFY_EMAIL";
            case RESET_PASSWORD -> "RESET_PASSWORD";
        };
    }
}
