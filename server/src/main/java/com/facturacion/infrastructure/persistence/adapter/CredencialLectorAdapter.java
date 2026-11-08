package com.facturacion.infrastructure.persistence.adapter;

import com.facturacion.application.port.out.CredencialPort;
import com.facturacion.application.port.out.CredencialNoConfiguradaException;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.infrastructure.crypto.CredencialCifrado;
import com.facturacion.infrastructure.crypto.KeyWrapper;
import com.facturacion.infrastructure.persistence.tenancy.TenantTransactions;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Lee y descifra la credencial activa del tenant. Si el tenant tiene varios CUIT activos en un
 * ambiente, usa la credencial más reciente.
 */
@Component
public class CredencialLectorAdapter implements CredencialPort {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;
    private final KeyWrapper keyWrapper;
    private final CredencialCifrado cifrado;

    public CredencialLectorAdapter(TenantTransactions transactions, JdbcClient jdbc, KeyWrapper keyWrapper,
            CredencialCifrado cifrado) {
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.keyWrapper = keyWrapper;
        this.cifrado = cifrado;
    }

    @Override
    public CredencialDescifrada obtenerActiva(UUID tenantId, Ambiente ambiente) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                                SELECT id, cuit_ciphertext, certificate_ciphertext, private_key_ciphertext,
                                    wrapped_dek, kek_id
                                FROM credentials
                                WHERE environment = :ambiente AND status = 'ACTIVE'
                                ORDER BY created_at DESC LIMIT 1
                                """)
                        .param("ambiente", ambiente.name())
                        .query((rs, fila) -> {
                            UUID id = rs.getObject("id", UUID.class);
                            byte[] dek = keyWrapper.desenvolver(rs.getBytes("wrapped_dek"), rs.getString("kek_id"));
                            long cuit = Long.parseLong(new String(
                                    cifrado.descifrar(id, "cuit", rs.getBytes("cuit_ciphertext"), dek),
                                    StandardCharsets.UTF_8));
                            return new CredencialDescifrada(id, tenantId, ambiente, cuit,
                                    cifrado.descifrar(id, "certificate", rs.getBytes("certificate_ciphertext"), dek),
                                    cifrado.descifrar(id, "private_key", rs.getBytes("private_key_ciphertext"), dek),
                                    dek);
                        })
                        .optional())
                .orElseThrow(() -> new CredencialNoConfiguradaException(ambiente));
    }
}
