package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.CredentialNotConfiguredException;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.infrastructure.crypto.CredentialEncryption;
import com.invoicing.infrastructure.crypto.KeyWrapper;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Reads and decrypts the tenant's active credential. If the tenant has several active CUITs in an
 * environment, the most recent credential is used.
 *
 * <p>A delegated credential is completed with the platform's own certificate: the active certificate of
 * the platform company ({@code app.delegation.tenant-id}) in that environment.
 */
@Component
public class CredentialReaderAdapter implements CredentialPort {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;
    private final KeyWrapper keyWrapper;
    private final CredentialEncryption encrypted;
    private final UUID platformTenantId;

    public CredentialReaderAdapter(TenantTransactions transactions, JdbcClient jdbc, KeyWrapper keyWrapper,
            CredentialEncryption encrypted, @Value("${app.delegation.tenant-id:}") String platformTenantId) {
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.keyWrapper = keyWrapper;
        this.encrypted = encrypted;
        this.platformTenantId = platformTenantId == null || platformTenantId.isBlank()
                ? null : UUID.fromString(platformTenantId.strip());
    }

    @Override
    public DecryptedCredential getActive(UUID tenantId, Environment environment) {
        DecryptedCredential credential = read(tenantId, environment, false)
                .orElseThrow(() -> new CredentialNotConfiguredException(environment));
        if (credential.certificatePem() != null) {
            return credential;
        }
        // Delegated: signed with the platform's certificate
        DecryptedCredential signer = platformCredential(environment)
                .orElseThrow(() -> new CredentialNotConfiguredException(environment));
        return DecryptedCredential.delegated(credential.id(), tenantId, credential.cuit(), signer);
    }

    @Override
    public Optional<Long> delegateCuit(Environment environment) {
        return platformCredential(environment).map(DecryptedCredential::cuit);
    }

    @Override
    public boolean isPlatform(UUID tenantId) {
        return tenantId.equals(platformTenantId);
    }

    @Override
    public long cuitOf(UUID tenantId, UUID credentialId) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                                SELECT cuit_ciphertext, wrapped_dek, kek_id FROM credentials WHERE id = :id
                                """)
                .param("id", credentialId)
                .query((rs, row) -> {
                    byte[] dek = keyWrapper.unwrap(rs.getBytes("wrapped_dek"), rs.getString("kek_id"));
                    return Long.parseLong(new String(
                            encrypted.decrypt(credentialId, "cuit", rs.getBytes("cuit_ciphertext"), dek),
                            StandardCharsets.UTF_8));
                })
                .single());
    }

    @Override
    public Optional<DecryptedCredential> platformCredential(Environment environment) {
        return platformTenantId == null ? Optional.empty() : read(platformTenantId, environment, true);
    }

    /** @param ownCertificate only credentials with their own certificate (never a delegated one) */
    private Optional<DecryptedCredential> read(UUID tenantId, Environment environment, boolean ownCertificate) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                                SELECT id, cuit_ciphertext, certificate_ciphertext, private_key_ciphertext,
                                    wrapped_dek, kek_id
                                FROM credentials
                                WHERE environment = :environment AND status = 'ACTIVE'
                                """ + (ownCertificate ? " AND kind = 'CERTIFICATE'" : "") + """

                                ORDER BY created_at DESC LIMIT 1
                                """)
                .param("environment", environment.name())
                .query((rs, row) -> {
                    UUID id = rs.getObject("id", UUID.class);
                    byte[] dek = keyWrapper.unwrap(rs.getBytes("wrapped_dek"), rs.getString("kek_id"));
                    long cuit = Long.parseLong(new String(
                            encrypted.decrypt(id, "cuit", rs.getBytes("cuit_ciphertext"), dek),
                            StandardCharsets.UTF_8));
                    byte[] certificate = rs.getBytes("certificate_ciphertext");
                    if (certificate == null) {
                        return new DecryptedCredential(id, tenantId, environment, cuit, null, null, dek);
                    }
                    return new DecryptedCredential(id, tenantId, environment, cuit,
                            encrypted.decrypt(id, "certificate", certificate, dek),
                            encrypted.decrypt(id, "private_key", rs.getBytes("private_key_ciphertext"), dek),
                            dek);
                })
                .optional());
    }
}
