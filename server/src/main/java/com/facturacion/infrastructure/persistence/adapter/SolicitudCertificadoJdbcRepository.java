package com.facturacion.infrastructure.persistence.adapter;

import com.facturacion.application.port.out.SolicitudCertificadoRepository;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.infrastructure.crypto.CredencialCifrado;
import com.facturacion.infrastructure.crypto.CuitHasher;
import com.facturacion.infrastructure.crypto.KeyWrapper;
import com.facturacion.infrastructure.crypto.KeyWrapper.DekEnvuelta;
import com.facturacion.infrastructure.persistence.tenancy.TenantTransactions;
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
public class SolicitudCertificadoJdbcRepository implements SolicitudCertificadoRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;
    private final KeyWrapper keyWrapper;
    private final CredencialCifrado cifrado;
    private final CuitHasher cuitHasher;
    private final SecureRandom random = new SecureRandom();

    public SolicitudCertificadoJdbcRepository(TenantTransactions transactions, JdbcClient jdbc, KeyWrapper keyWrapper,
            CredencialCifrado cifrado, CuitHasher cuitHasher) {
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.keyWrapper = keyWrapper;
        this.cifrado = cifrado;
        this.cuitHasher = cuitHasher;
    }

    @Override
    public void guardar(UUID tenantId, Ambiente ambiente, long cuit, String alias, byte[] clavePrivadaPem, Instant expira) {
        UUID id = UUID.randomUUID();
        byte[] dek = new byte[32];
        random.nextBytes(dek);
        DekEnvuelta envuelta = keyWrapper.envolver(dek);
        byte[] cuitHash = cuitHasher.hash(cuit);
        transactions.executeInNewTransaction(tenantId, () -> {
            jdbc.sql("DELETE FROM credential_requests WHERE environment = :ambiente AND cuit_hash = :cuitHash")
                    .param("ambiente", ambiente.name())
                    .param("cuitHash", cuitHash)
                    .update();
            return jdbc.sql("""
                            INSERT INTO credential_requests (id, tenant_id, environment, cuit_ciphertext, cuit_hash, alias,
                                private_key_ciphertext, wrapped_dek, kek_id, expires_at)
                            VALUES (:id, :tenantId, :ambiente, :cuit, :cuitHash, :alias, :clave, :dek, :kekId, :expira)
                            """)
                    .param("id", id)
                    .param("tenantId", tenantId)
                    .param("ambiente", ambiente.name())
                    .param("cuit", cifrado.cifrar(id, "cuit", Long.toString(cuit).getBytes(StandardCharsets.UTF_8), dek))
                    .param("cuitHash", cuitHash)
                    .param("alias", alias)
                    .param("clave", cifrado.cifrar(id, "private_key", clavePrivadaPem, dek))
                    .param("dek", envuelta.valor())
                    .param("kekId", envuelta.kekId())
                    .param("expira", utc(expira))
                    .update();
        });
    }

    @Override
    public Optional<byte[]> clavePendiente(UUID tenantId, Ambiente ambiente, long cuit, Instant ahora) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        SELECT id, private_key_ciphertext, wrapped_dek, kek_id FROM credential_requests
                        WHERE environment = :ambiente AND cuit_hash = :cuitHash AND expires_at > :ahora
                        """)
                .param("ambiente", ambiente.name())
                .param("cuitHash", cuitHasher.hash(cuit))
                .param("ahora", utc(ahora))
                .query((rs, fila) -> {
                    UUID id = rs.getObject("id", UUID.class);
                    byte[] dek = keyWrapper.desenvolver(rs.getBytes("wrapped_dek"), rs.getString("kek_id"));
                    return cifrado.descifrar(id, "private_key", rs.getBytes("private_key_ciphertext"), dek);
                })
                .optional());
    }

    @Override
    public void borrar(UUID tenantId, Ambiente ambiente, long cuit) {
        transactions.executeInNewTransaction(tenantId, () -> jdbc.sql(
                        "DELETE FROM credential_requests WHERE environment = :ambiente AND cuit_hash = :cuitHash")
                .param("ambiente", ambiente.name())
                .param("cuitHash", cuitHasher.hash(cuit))
                .update());
    }

    @Override
    public List<SolicitudPendiente> pendientes(UUID tenantId, Instant ahora) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        SELECT id, environment, cuit_ciphertext, alias, wrapped_dek, kek_id, created_at, expires_at
                        FROM credential_requests WHERE expires_at > :ahora ORDER BY created_at DESC
                        """)
                .param("ahora", utc(ahora))
                .query((rs, fila) -> {
                    UUID id = rs.getObject("id", UUID.class);
                    byte[] dek = keyWrapper.desenvolver(rs.getBytes("wrapped_dek"), rs.getString("kek_id"));
                    long cuit = Long.parseLong(new String(
                            cifrado.descifrar(id, "cuit", rs.getBytes("cuit_ciphertext"), dek), StandardCharsets.UTF_8));
                    return new SolicitudPendiente(Ambiente.valueOf(rs.getString("environment")), cuit,
                            rs.getString("alias"), instante(rs, "created_at"), instante(rs, "expires_at"));
                })
                .list());
    }

    private static Instant instante(ResultSet rs, String columna) throws SQLException {
        return rs.getObject(columna, OffsetDateTime.class).toInstant();
    }

    private static OffsetDateTime utc(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }
}
