package com.facturacion.infrastructure.persistence.adapter;

import com.facturacion.application.port.in.GestionarApiKeysUseCase.ApiKeyResumen;
import com.facturacion.application.port.out.ApiKeyRepository;
import com.facturacion.domain.certificado.Ambiente;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * api_keys y tenants no tienen RLS: la clave se resuelve antes de conocer el tenant. Por eso cada
 * consulta del dashboard filtra por tenant_id de forma explícita.
 */
@Repository
public class ApiKeyJdbcRepository implements ApiKeyRepository {

    private static final String COLUMNAS = "id, name, environment, key_prefix, created_at, last_used_at, revoked_at";

    private final JdbcClient jdbc;

    public ApiKeyJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ApiKeyRegistrada> buscarPorHash(byte[] hash) {
        return jdbc.sql("""
                        SELECT k.id, k.tenant_id, k.environment, k.expires_at, k.revoked_at, t.status
                        FROM api_keys k JOIN tenants t ON t.id = k.tenant_id
                        WHERE k.key_hash = :hash
                        """)
                .param("hash", hash)
                .query((rs, fila) -> new ApiKeyRegistrada(
                        rs.getObject("id", UUID.class),
                        rs.getObject("tenant_id", UUID.class),
                        Ambiente.valueOf(rs.getString("environment")),
                        instante(rs, "expires_at"),
                        instante(rs, "revoked_at"),
                        "ACTIVE".equals(rs.getString("status"))))
                .optional();
    }

    @Override
    public void registrarUso(UUID apiKeyId) {
        // Como mucho una escritura por minuto y clave
        jdbc.sql("""
                        UPDATE api_keys SET last_used_at = now()
                        WHERE id = :id AND (last_used_at IS NULL OR last_used_at < now() - interval '1 minute')
                        """)
                .param("id", apiKeyId)
                .update();
    }

    @Override
    public ApiKeyResumen guardar(UUID tenantId, Ambiente ambiente, String nombre, String prefijo, byte[] hash) {
        return jdbc.sql("""
                        INSERT INTO api_keys (tenant_id, name, environment, key_prefix, key_hash)
                        VALUES (:tenantId, :nombre, :ambiente, :prefijo, :hash)
                        RETURNING\s""" + COLUMNAS)
                .param("tenantId", tenantId)
                .param("nombre", nombre)
                .param("ambiente", ambiente.name())
                .param("prefijo", prefijo)
                .param("hash", hash)
                .query(ApiKeyJdbcRepository::resumen)
                .single();
    }

    @Override
    public List<ApiKeyResumen> listar(UUID tenantId) {
        return jdbc.sql("SELECT " + COLUMNAS + " FROM api_keys WHERE tenant_id = :tenantId ORDER BY created_at DESC")
                .param("tenantId", tenantId)
                .query(ApiKeyJdbcRepository::resumen)
                .list();
    }

    @Override
    public Optional<ApiKeyResumen> revocar(UUID tenantId, UUID apiKeyId) {
        return jdbc.sql("""
                        UPDATE api_keys SET revoked_at = coalesce(revoked_at, now())
                        WHERE id = :id AND tenant_id = :tenantId
                        RETURNING\s""" + COLUMNAS)
                .param("id", apiKeyId)
                .param("tenantId", tenantId)
                .query(ApiKeyJdbcRepository::resumen)
                .optional();
    }

    private static ApiKeyResumen resumen(ResultSet rs, int fila) throws SQLException {
        return new ApiKeyResumen(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                Ambiente.valueOf(rs.getString("environment")),
                rs.getString("key_prefix"),
                instante(rs, "created_at"),
                instante(rs, "last_used_at"),
                instante(rs, "revoked_at"));
    }

    private static Instant instante(ResultSet rs, String columna) throws SQLException {
        OffsetDateTime valor = rs.getObject(columna, OffsetDateTime.class);
        return valor == null ? null : valor.toInstant();
    }
}
