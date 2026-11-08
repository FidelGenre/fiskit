package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.CertificateRequestRepository;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.infrastructure.crypto.CredentialEncryption;
import com.invoicing.infrastructure.crypto.CuitHasher;
import com.invoicing.infrastructure.crypto.KeyWrapper;
import com.invoicing.infrastructure.crypto.KeyWrapper.WrappedDek;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Claves pendientes con cifrado de sobre, igual que credentials: una DEK por fila, envuelta por la KEK. */
@Repository
public class CertificateRequestJdbcRepository implements CertificateRequestRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;
    private final KeyWrapper keyWrapper;
    private final CredentialEncryption encrypted;
    private final CuitHasher cuitHasher;
    private final SecureRandom random = new SecureRandom();

    public CertificateRequestJdbcRepository(TenantTransactions transactions, JdbcClient jdbc, KeyWrapper keyWrapper,
            CredentialEncryption encrypted, CuitHasher cuitHasher) {
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.keyWrapper = keyWrapper;
        this.encrypted = encrypted;
        this.cuitHasher = cuitHasher;
    }

    @Override
    public void save(UUID tenantId, Environment environment, long cuit, String alias, byte[] privateKeyPem, Instant expires) {
        UUID id = UUID.randomUUID();
        byte[] dek = new byte[32];
        random.nextBytes(dek);
        WrappedDek wrapped = keyWrapper.wrap(dek);
        byte[] cuitHash = cuitHasher.hash(cuit);
        transactions.executeInNewTransaction(tenantId, () -> {
            jdbc.sql("DELETE FROM credential_requests WHERE environment = :environment AND cuit_hash = :cuitHash")
                    .param("environment", environment.name())
                    .param("cuitHash", cuitHash)
                    .update();
            return jdbc.sql("""
                            INSERT INTO credential_requests (id, tenant_id, environment, cuit_ciphertext, cuit_hash, alias,
                                private_key_ciphertext, wrapped_dek, kek_id, expires_at)
                            VALUES (:id, :tenantId, :environment, :cuit, :cuitHash, :alias, :key, :dek, :kekId, :expires)
                            """)
                    .param("id", id)
                    .param("tenantId", tenantId)
                    .param("environment", environment.name())
                    .param("cuit", encrypted.encrypt(id, "cuit", Long.toString(cuit).getBytes(StandardCharsets.UTF_8), dek))
                    .param("cuitHash", cuitHash)
                    .param("alias", alias)
                    .param("key", encrypted.encrypt(id, "private_key", privateKeyPem, dek))
                    .param("dek", wrapped.value())
                    .param("kekId", wrapped.kekId())
                    .param("expires", utc(expires))
                    .update();
        });
    }

    @Override
    public Optional<byte[]> pendingKey(UUID tenantId, Environment environment, long cuit, Instant now) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        SELECT id, private_key_ciphertext, wrapped_dek, kek_id FROM credential_requests
                        WHERE environment = :environment AND cuit_hash = :cuitHash AND expires_at > :now
                        """)
                .param("environment", environment.name())
                .param("cuitHash", cuitHasher.hash(cuit))
                .param("now", utc(now))
                .query((rs, row) -> {
                    UUID id = rs.getObject("id", UUID.class);
                    byte[] dek = keyWrapper.unwrap(rs.getBytes("wrapped_dek"), rs.getString("kek_id"));
                    return encrypted.decrypt(id, "private_key", rs.getBytes("private_key_ciphertext"), dek);
                })
                .optional());
    }

    @Override
    public void delete(UUID tenantId, Environment environment, long cuit) {
        transactions.executeInNewTransaction(tenantId, () -> jdbc.sql(
                        "DELETE FROM credential_requests WHERE environment = :environment AND cuit_hash = :cuitHash")
                .param("environment", environment.name())
                .param("cuitHash", cuitHasher.hash(cuit))
                .update());
    }

    @Override
    public List<PendingRequest> pending(UUID tenantId, Instant now) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        SELECT id, environment, cuit_ciphertext, alias, wrapped_dek, kek_id, created_at, expires_at
                        FROM credential_requests WHERE expires_at > :now ORDER BY created_at DESC
                        """)
                .param("now", utc(now))
                .query((rs, row) -> {
                    UUID id = rs.getObject("id", UUID.class);
                    byte[] dek = keyWrapper.unwrap(rs.getBytes("wrapped_dek"), rs.getString("kek_id"));
                    long cuit = Long.parseLong(new String(
                            encrypted.decrypt(id, "cuit", rs.getBytes("cuit_ciphertext"), dek), StandardCharsets.UTF_8));
                    return new PendingRequest(Environment.valueOf(rs.getString("environment")), cuit,
                            rs.getString("alias"), instant(rs, "created_at"), instant(rs, "expires_at"));
                })
                .list());
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class).toInstant();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
