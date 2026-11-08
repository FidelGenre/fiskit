package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Private keys we generated while the company obtains the certificate. The adapter encrypts them. */
public interface CertificateRequestRepository {

    /** Stores the key, replacing the pending one for the same CUIT and environment, if any. */
    void save(UUID tenantId, Environment environment, long cuit, String alias, byte[] privateKeyPem, Instant expires);

    /** Pending, unexpired key for the CUIT and environment. */
    Optional<byte[]> pendingKey(UUID tenantId, Environment environment, long cuit, Instant now);

    void delete(UUID tenantId, Environment environment, long cuit);

    /** Unexpired requests, most recent first. */
    List<PendingRequest> pending(UUID tenantId, Instant now);

    record PendingRequest(Environment environment, long cuit, String alias, Instant createdAt, Instant expiresAt) {
    }
}
