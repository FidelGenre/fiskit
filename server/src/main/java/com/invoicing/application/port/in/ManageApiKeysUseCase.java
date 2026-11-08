package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ManageApiKeysUseCase {

    /**
     * Genera una API key. El secreto se devuelve solo en esta respuesta: se guarda únicamente su hash,
     * así que después no se puede volver a mostrar.
     */
    CreatedApiKey create(DashboardSession session, Environment environment, String name);

    List<ApiKeySummary> list(DashboardSession session);

    /** @throws RecursoNoEncontradoException si la clave no existe para el tenant */
    ApiKeySummary revoke(DashboardSession session, UUID apiKeyId);

    /** @param prefijo los primeros caracteres de la clave, para reconocerla sin exponerla */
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
