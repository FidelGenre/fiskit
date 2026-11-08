package com.invoicing.application.port.out;

import com.invoicing.application.port.in.ManageApiKeysUseCase.ApiKeySummary;
import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApiKeyRepository {

    /** Looks up by the SHA-256 of the full key; the key is never stored. */
    Optional<ApiKeyRegistered> findByHash(byte[] hash);

    /** Updates last_used_at. May skip very frequent writes to spare the database. */
    void recordUsage(UUID apiKeyId);

    ApiKeySummary save(UUID tenantId, Environment environment, String name, String prefix, byte[] hash);

    List<ApiKeySummary> list(UUID tenantId);

    /** @return empty if the key does not exist for the tenant */
    Optional<ApiKeySummary> revoke(UUID tenantId, UUID apiKeyId);

    /**
     * @param expiresAt null if it never expires
     * @param revokedAt null if it is active
     */
    record ApiKeyRegistered(
            UUID id, UUID tenantId, Environment environment, Instant expiresAt, Instant revokedAt, boolean tenantActive) {
    }
}
