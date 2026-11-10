package com.invoicing.application.port.out;

import com.invoicing.application.port.in.ManageWebhooksUseCase.Delivery;
import com.invoicing.application.port.in.ManageWebhooksUseCase.Endpoint;
import com.invoicing.domain.certificate.Environment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Webhook endpoints and their deliveries. The events of invoices are queued by the invoice repository. */
public interface WebhookRepository {

    Optional<Endpoint> find(UUID tenantId, Environment environment);

    /** Creates the endpoint with a new secret, or changes only its URL. */
    Endpoint save(UUID tenantId, Environment environment, String url);

    Endpoint rotateSecret(UUID tenantId, Environment environment);

    void delete(UUID tenantId, Environment environment);

    /** Queues a webhook.test event; false if there is no endpoint. */
    boolean enqueueTest(UUID tenantId, Environment environment);

    List<Delivery> deliveries(UUID tenantId, Environment environment, int limit);
}
