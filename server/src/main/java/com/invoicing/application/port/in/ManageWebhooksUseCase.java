package com.invoicing.application.port.in;

import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The company's webhook endpoint, one per environment: FisKit calls it when an invoice reaches a final
 * status (invoice.authorized, invoice.rejected, invoice.failed), signed with the endpoint's secret.
 */
public interface ManageWebhooksUseCase {

    Optional<Endpoint> endpoint(UUID tenantId, Environment environment);

    /**
     * Creates the endpoint with a new secret, or changes its URL keeping the secret.
     *
     * @throws InvalidDataException if the URL is not https or points to a private address
     */
    Endpoint save(UUID tenantId, Environment environment, String url);

    /** A new secret; the old one stops working at once. */
    Endpoint rotateSecret(UUID tenantId, Environment environment);

    void delete(UUID tenantId, Environment environment);

    /**
     * Queues a webhook.test event to check the endpoint.
     *
     * @throws ResourceNotFoundException if there is no endpoint in that environment
     */
    void sendTest(UUID tenantId, Environment environment);

    /** The latest deliveries, newest first. */
    List<Delivery> deliveries(UUID tenantId, Environment environment, int limit);

    record Endpoint(String url, String secret, Instant createdAt) {
    }

    /**
     * @param status PENDING, DELIVERED or FAILED
     * @param lastStatusCode HTTP status the endpoint answered; null if it could not be reached
     */
    record Delivery(UUID id, String eventType, UUID invoiceId, String status, int attempts, Integer lastStatusCode,
            String lastError, Instant createdAt, Instant deliveredAt) {
    }
}
