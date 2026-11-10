package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.in.ManageCredentialsUseCase.CredentialSummary;
import com.invoicing.application.port.out.CredentialRepository;
import com.invoicing.application.port.out.CertificateValidatorPort.CertificateInfo;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.infrastructure.crypto.CredentialEncryption;
import com.invoicing.infrastructure.crypto.CuitHasher;
import com.invoicing.infrastructure.crypto.KeyWrapper;
import com.invoicing.infrastructure.crypto.KeyWrapper.WrappedDek;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Creates and lists credentials with envelope encryption: one DEK per row, wrapped by the KEK. */
@Repository
public class CredentialJdbcRepository implements CredentialRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;
    private final KeyWrapper keyWrapper;
    private final CredentialEncryption encrypted;
    private final CuitHasher cuitHasher;
    private final SecureRandom random = new SecureRandom();

    public CredentialJdbcRepository(TenantTransactions transactions, JdbcClient jdbc, KeyWrapper keyWrapper,
            CredentialEncryption encrypted, CuitHasher cuitHasher) {
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.keyWrapper = keyWrapper;
        this.encrypted = encrypted;
        this.cuitHasher = cuitHasher;
    }

    @Override
    public CredentialSummary register(UUID tenantId, Environment environment, long cuit, byte[] certificatePem,
            byte[] privateKeyPem, CertificateInfo info) {
        // The id is generated before encrypting: it is part of each field's context
        UUID id = UUID.randomUUID();
        byte[] dek = new byte[32];
        random.nextBytes(dek);
        WrappedDek wrapped = keyWrapper.wrap(dek);
        byte[] cuitHash = cuitHasher.hash(cuit);

        return transactions.executeInNewTransaction(tenantId, () -> {
            jdbc.sql("""
                            UPDATE credentials SET status = 'REPLACED'
                            WHERE tenant_id = :tenantId AND environment = :environment AND cuit_hash = :cuitHash
                              AND status = 'ACTIVE'
                            """)
                    .param("tenantId", tenantId)
                    .param("environment", environment.name())
                    .param("cuitHash", cuitHash)
                    .update();
            jdbc.sql("""
                            INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                                certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id,
                                certificate_sha256, valid_from, valid_until)
                            VALUES (:id, :tenantId, :environment, :cuit, :cuitHash, :certificate, :key, :dek, :kekId,
                                :sha256, :from, :until)
                            """)
                    .param("id", id)
                    .param("tenantId", tenantId)
                    .param("environment", environment.name())
                    .param("cuit", encrypted.encrypt(id, "cuit", Long.toString(cuit).getBytes(StandardCharsets.UTF_8), dek))
                    .param("cuitHash", cuitHash)
                    .param("certificate", encrypted.encrypt(id, "certificate", certificatePem, dek))
                    .param("key", encrypted.encrypt(id, "private_key", privateKeyPem, dek))
                    .param("dek", wrapped.value())
                    .param("kekId", wrapped.kekId())
                    .param("sha256", info.sha256())
                    .param("from", utc(info.validFrom()))
                    .param("until", utc(info.validUntil()))
                    .update();
            return listInTransaction().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
        });
    }

    @Override
    public CredentialSummary registerDelegated(UUID tenantId, Environment environment, long cuit) {
        UUID id = UUID.randomUUID();
        byte[] dek = new byte[32];
        random.nextBytes(dek);
        WrappedDek wrapped = keyWrapper.wrap(dek);
        byte[] cuitHash = cuitHasher.hash(cuit);

        return transactions.executeInNewTransaction(tenantId, () -> {
            jdbc.sql("""
                            UPDATE credentials SET status = 'REPLACED'
                            WHERE tenant_id = :tenantId AND environment = :environment AND cuit_hash = :cuitHash
                              AND status = 'ACTIVE'
                            """)
                    .param("tenantId", tenantId)
                    .param("environment", environment.name())
                    .param("cuitHash", cuitHash)
                    .update();
            jdbc.sql("""
                            INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                                wrapped_dek, kek_id, kind)
                            VALUES (:id, :tenantId, :environment, :cuit, :cuitHash, :dek, :kekId, 'DELEGATED')
                            """)
                    .param("id", id)
                    .param("tenantId", tenantId)
                    .param("environment", environment.name())
                    .param("cuit", encrypted.encrypt(id, "cuit", Long.toString(cuit).getBytes(StandardCharsets.UTF_8), dek))
                    .param("cuitHash", cuitHash)
                    .param("dek", wrapped.value())
                    .param("kekId", wrapped.kekId())
                    .update();
            return listInTransaction().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
        });
    }

    @Override
    public List<CredentialSummary> list(UUID tenantId) {
        return transactions.executeInNewTransaction(tenantId, this::listInTransaction);
    }

    private List<CredentialSummary> listInTransaction() {
        return jdbc.sql("""
                        SELECT id, environment, cuit_ciphertext, wrapped_dek, kek_id, valid_from, valid_until,
                            status, created_at, kind
                        FROM credentials ORDER BY created_at DESC
                        """)
                .query((rs, row) -> {
                    UUID id = rs.getObject("id", UUID.class);
                    byte[] dek = keyWrapper.unwrap(rs.getBytes("wrapped_dek"), rs.getString("kek_id"));
                    String cuit = new String(encrypted.decrypt(id, "cuit", rs.getBytes("cuit_ciphertext"), dek),
                            StandardCharsets.UTF_8);
                    return new CredentialSummary(id, Environment.valueOf(rs.getString("environment")), Long.parseLong(cuit),
                            instant(rs, "valid_from"), instant(rs, "valid_until"), rs.getString("status"),
                            instant(rs, "created_at"), "DELEGATED".equals(rs.getString("kind")));
                })
                .list();
    }

    private static Instant instant(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
