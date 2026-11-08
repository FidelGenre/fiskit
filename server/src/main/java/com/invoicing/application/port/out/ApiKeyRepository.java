package com.invoicing.application.port.out;

import com.invoicing.application.port.in.ManageApiKeysUseCase.ApiKeySummary;
import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApiKeyRepository {

    /** Busca por el SHA-256 de la clave completa; la clave nunca se guarda. */
    Optional<ApiKeyRegistered> findByHash(byte[] hash);

    /** Actualiza last_used_at. Puede omitir escrituras muy seguidas para no cargar la base. */
    void recordUsage(UUID apiKeyId);

    ApiKeySummary save(UUID tenantId, Environment environment, String name, String prefix, byte[] hash);

    List<ApiKeySummary> list(UUID tenantId);

    /** @return vacío si la clave no existe para el tenant */
    Optional<ApiKeySummary> revoke(UUID tenantId, UUID apiKeyId);

    /**
     * @param expiraEn null si no vence
     * @param revocadaEn null si está vigente
     */
    record ApiKeyRegistered(
            UUID id, UUID tenantId, Environment environment, Instant expiresAt, Instant revokedAt, boolean tenantActive) {
    }
}
