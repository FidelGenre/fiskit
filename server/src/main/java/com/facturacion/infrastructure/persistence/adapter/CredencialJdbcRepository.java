package com.facturacion.infrastructure.persistence.adapter;

import com.facturacion.application.port.in.GestionarCredencialesUseCase.CredencialResumen;
import com.facturacion.application.port.out.CredencialRepository;
import com.facturacion.application.port.out.ValidadorCertificadoPort.CertificadoInfo;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.infrastructure.crypto.CredencialCifrado;
import com.facturacion.infrastructure.crypto.CuitHasher;
import com.facturacion.infrastructure.crypto.KeyWrapper;
import com.facturacion.infrastructure.crypto.KeyWrapper.DekEnvuelta;
import com.facturacion.infrastructure.persistence.tenancy.TenantTransactions;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Alta y listado de credenciales con cifrado de sobre: una DEK por fila, envuelta por la KEK. */
@Repository
public class CredencialJdbcRepository implements CredencialRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;
    private final KeyWrapper keyWrapper;
    private final CredencialCifrado cifrado;
    private final CuitHasher cuitHasher;
    private final SecureRandom random = new SecureRandom();

    public CredencialJdbcRepository(TenantTransactions transactions, JdbcClient jdbc, KeyWrapper keyWrapper,
            CredencialCifrado cifrado, CuitHasher cuitHasher) {
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.keyWrapper = keyWrapper;
        this.cifrado = cifrado;
        this.cuitHasher = cuitHasher;
    }

    @Override
    public CredencialResumen registrar(UUID tenantId, Ambiente ambiente, long cuit, byte[] certificadoPem,
            byte[] clavePrivadaPem, CertificadoInfo info) {
        // El id se genera antes de cifrar: forma parte del contexto de cada campo
        UUID id = UUID.randomUUID();
        byte[] dek = new byte[32];
        random.nextBytes(dek);
        DekEnvuelta envuelta = keyWrapper.envolver(dek);
        byte[] cuitHash = cuitHasher.hash(cuit);

        return transactions.executeInNewTransaction(tenantId, () -> {
            jdbc.sql("""
                            UPDATE credentials SET status = 'REPLACED'
                            WHERE tenant_id = :tenantId AND environment = :ambiente AND cuit_hash = :cuitHash
                              AND status = 'ACTIVE'
                            """)
                    .param("tenantId", tenantId)
                    .param("ambiente", ambiente.name())
                    .param("cuitHash", cuitHash)
                    .update();
            jdbc.sql("""
                            INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                                certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id,
                                certificate_sha256, valid_from, valid_until)
                            VALUES (:id, :tenantId, :ambiente, :cuit, :cuitHash, :certificado, :clave, :dek, :kekId,
                                :sha256, :desde, :hasta)
                            """)
                    .param("id", id)
                    .param("tenantId", tenantId)
                    .param("ambiente", ambiente.name())
                    .param("cuit", cifrado.cifrar(id, "cuit", Long.toString(cuit).getBytes(StandardCharsets.UTF_8), dek))
                    .param("cuitHash", cuitHash)
                    .param("certificado", cifrado.cifrar(id, "certificate", certificadoPem, dek))
                    .param("clave", cifrado.cifrar(id, "private_key", clavePrivadaPem, dek))
                    .param("dek", envuelta.valor())
                    .param("kekId", envuelta.kekId())
                    .param("sha256", info.sha256())
                    .param("desde", utc(info.validoDesde()))
                    .param("hasta", utc(info.validoHasta()))
                    .update();
            return listarEnTransaccion().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
        });
    }

    @Override
    public List<CredencialResumen> listar(UUID tenantId) {
        return transactions.executeInNewTransaction(tenantId, this::listarEnTransaccion);
    }

    private List<CredencialResumen> listarEnTransaccion() {
        return jdbc.sql("""
                        SELECT id, environment, cuit_ciphertext, wrapped_dek, kek_id, valid_from, valid_until,
                            status, created_at
                        FROM credentials ORDER BY created_at DESC
                        """)
                .query((rs, fila) -> {
                    UUID id = rs.getObject("id", UUID.class);
                    byte[] dek = keyWrapper.desenvolver(rs.getBytes("wrapped_dek"), rs.getString("kek_id"));
                    String cuit = new String(cifrado.descifrar(id, "cuit", rs.getBytes("cuit_ciphertext"), dek),
                            StandardCharsets.UTF_8);
                    return new CredencialResumen(id, Ambiente.valueOf(rs.getString("environment")), Long.parseLong(cuit),
                            instante(rs, "valid_from"), instante(rs, "valid_until"), rs.getString("status"),
                            instante(rs, "created_at"));
                })
                .list();
    }

    private static Instant instante(java.sql.ResultSet rs, String columna) throws java.sql.SQLException {
        return rs.getObject(columna, OffsetDateTime.class).toInstant();
    }

    private static OffsetDateTime utc(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }
}
