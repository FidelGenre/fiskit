package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ManageApiKeysUseCase {

    /**
     * Generates an API key. The secret is returned only in this response: only its hash is stored, so it
     * cannot be shown again.
     */
    CreatedApiKey create(DashboardSession session, Environment environment, String name);

    List<ApiKeySummary> list(DashboardSession session);

    /** @throws ResourceNotFoundException if the key does not exist for the tenant */
    ApiKeySummary revoke(DashboardSession session, UUID apiKeyId);

    /** @param prefix the first characters of the key, to recognize it without exposing it */
    record ApiKeySummary(UUID id, String name, Environment environment, String prefix, Instant createdAt,
            Instant lastUsedAt, Instant revokedAt) {
    }

    record CreatedApiKey(ApiKeySummary summary, String secret) {

        @Override
        public String toString() {
            return "ApiKeyCreada[" + summary + "]";
        }
    }
}
