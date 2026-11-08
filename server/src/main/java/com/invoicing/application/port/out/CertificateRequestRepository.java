package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Claves privadas generadas por nosotros mientras la empresa tramita el certificado. El adaptador las cifra. */
public interface CertificateRequestRepository {

    /** Guarda la clave y reemplaza la pendiente del mismo CUIT y ambiente, si había. */
    void save(UUID tenantId, Environment environment, long cuit, String alias, byte[] privateKeyPem, Instant expires);

    /** Clave pendiente y no vencida del CUIT y ambiente. */
    Optional<byte[]> pendingKey(UUID tenantId, Environment environment, long cuit, Instant now);

    void delete(UUID tenantId, Environment environment, long cuit);

    /** Pedidos no vencidos, el más reciente primero. */
    List<PendingRequest> pending(UUID tenantId, Instant now);

    record PendingRequest(Environment environment, long cuit, String alias, Instant createdAt, Instant expiresAt) {
    }
}
