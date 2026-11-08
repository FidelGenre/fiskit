package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.CredentialNotConfiguredException;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.infrastructure.crypto.CredentialEncryption;
import com.invoicing.infrastructure.crypto.KeyWrapper;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Reads and decrypts the tenant's active credential. If the tenant has several active CUITs in an
 * environment, the most recent credential is used.
 */
@Component
public class CredentialReaderAdapter implements CredentialPort {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;
    private final KeyWrapper keyWrapper;
    private final CredentialEncryption encrypted;

    public CredentialReaderAdapter(TenantTransactions transactions, JdbcClient jdbc, KeyWrapper keyWrapper,
            CredentialEncryption encrypted) {
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.keyWrapper = keyWrapper;
        this.encrypted = encrypted;
    }

    @Override
    public DecryptedCredential getActive(UUID tenantId, Environment environment) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                                SELECT id, cuit_ciphertext, certificate_ciphertext, private_key_ciphertext,
                                    wrapped_dek, kek_id
                                FROM credentials
                                WHERE environment = :environment AND status = 'ACTIVE'
                                ORDER BY created_at DESC LIMIT 1
                                """)
                        .param("environment", environment.name())
                        .query((rs, row) -> {
                            UUID id = rs.getObject("id", UUID.class);
                            byte[] dek = keyWrapper.unwrap(rs.getBytes("wrapped_dek"), rs.getString("kek_id"));
                            long cuit = Long.parseLong(new String(
                                    encrypted.decrypt(id, "cuit", rs.getBytes("cuit_ciphertext"), dek),
                                    StandardCharsets.UTF_8));
                            return new DecryptedCredential(id, tenantId, environment, cuit,
                                    encrypted.decrypt(id, "certificate", rs.getBytes("certificate_ciphertext"), dek),
                                    encrypted.decrypt(id, "private_key", rs.getBytes("private_key_ciphertext"), dek),
                                    dek);
                        })
                        .optional())
                .orElseThrow(() -> new CredentialNotConfiguredException(environment));
    }
}
