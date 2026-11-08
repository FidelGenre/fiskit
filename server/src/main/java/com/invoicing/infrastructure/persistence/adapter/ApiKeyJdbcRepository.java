package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.in.ManageApiKeysUseCase.ApiKeySummary;
import com.invoicing.application.port.out.ApiKeyRepository;
import com.invoicing.domain.certificate.Environment;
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

    private static final String COLUMNS = "id, name, environment, key_prefix, created_at, last_used_at, revoked_at";

    private final JdbcClient jdbc;

    public ApiKeyJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ApiKeyRegistered> findByHash(byte[] hash) {
        return jdbc.sql("""
                        SELECT k.id, k.tenant_id, k.environment, k.expires_at, k.revoked_at, t.status
                        FROM api_keys k JOIN tenants t ON t.id = k.tenant_id
                        WHERE k.key_hash = :hash
                        """)
                .param("hash", hash)
                .query((rs, row) -> new ApiKeyRegistered(
                        rs.getObject("id", UUID.class),
                        rs.getObject("tenant_id", UUID.class),
                        Environment.valueOf(rs.getString("environment")),
                        instant(rs, "expires_at"),
                        instant(rs, "revoked_at"),
                        "ACTIVE".equals(rs.getString("status"))))
                .optional();
    }

    @Override
    public void recordUsage(UUID apiKeyId) {
        // Como mucho una escritura por minuto y clave
        jdbc.sql("""
                        UPDATE api_keys SET last_used_at = now()
                        WHERE id = :id AND (last_used_at IS NULL OR last_used_at < now() - interval '1 minute')
                        """)
                .param("id", apiKeyId)
                .update();
    }

    @Override
    public ApiKeySummary save(UUID tenantId, Environment environment, String name, String prefix, byte[] hash) {
        return jdbc.sql("""
                        INSERT INTO api_keys (tenant_id, name, environment, key_prefix, key_hash)
                        VALUES (:tenantId, :name, :environment, :prefix, :hash)
                        RETURNING\s""" + COLUMNS)
                .param("tenantId", tenantId)
                .param("name", name)
                .param("environment", environment.name())
                .param("prefix", prefix)
                .param("hash", hash)
                .query(ApiKeyJdbcRepository::summary)
                .single();
    }

    @Override
    public List<ApiKeySummary> list(UUID tenantId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM api_keys WHERE tenant_id = :tenantId ORDER BY created_at DESC")
                .param("tenantId", tenantId)
                .query(ApiKeyJdbcRepository::summary)
                .list();
    }

    @Override
    public Optional<ApiKeySummary> revoke(UUID tenantId, UUID apiKeyId) {
        return jdbc.sql("""
                        UPDATE api_keys SET revoked_at = coalesce(revoked_at, now())
                        WHERE id = :id AND tenant_id = :tenantId
                        RETURNING\s""" + COLUMNS)
                .param("id", apiKeyId)
                .param("tenantId", tenantId)
                .query(ApiKeyJdbcRepository::summary)
                .optional();
    }

    private static ApiKeySummary summary(ResultSet rs, int row) throws SQLException {
        return new ApiKeySummary(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                Environment.valueOf(rs.getString("environment")),
                rs.getString("key_prefix"),
                instant(rs, "created_at"),
                instant(rs, "last_used_at"),
                instant(rs, "revoked_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
