package com.invoicing.presentation.rest.internal;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.ManageWebhooksUseCase;
import com.invoicing.application.port.in.ManageWebhooksUseCase.Delivery;
import com.invoicing.application.port.in.ManageWebhooksUseCase.Endpoint;
import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** The company's webhook endpoint per environment and its latest deliveries. */
@RestController
@RequestMapping(path = "/internal/webhooks", produces = MediaType.APPLICATION_JSON_VALUE)
public class WebhooksController {

    private static final int DELIVERIES = 20;

    private final ManageWebhooksUseCase webhooks;

    public WebhooksController(ManageWebhooksUseCase webhooks) {
        this.webhooks = webhooks;
    }

    @GetMapping
    public WebhooksResponse get(@AuthenticationPrincipal DashboardSession session,
            @RequestParam(name = "environment", defaultValue = "live") String environment) {
        return response(session, InternalDtos.parseEnvironment(environment));
    }

    @PutMapping(path = "/{environment}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public WebhooksResponse save(@AuthenticationPrincipal DashboardSession session, @PathVariable String environment,
            @RequestBody UrlRequest payload) {
        Environment env = InternalDtos.parseEnvironment(environment);
        webhooks.save(session.tenantId(), env, payload.url());
        return response(session, env);
    }

    @PostMapping("/{environment}/rotate-secret")
    public WebhooksResponse rotate(@AuthenticationPrincipal DashboardSession session, @PathVariable String environment) {
        Environment env = InternalDtos.parseEnvironment(environment);
        webhooks.rotateSecret(session.tenantId(), env);
        return response(session, env);
    }

    @PostMapping("/{environment}/test")
    public ResponseEntity<Void> test(@AuthenticationPrincipal DashboardSession session, @PathVariable String environment) {
        webhooks.sendTest(session.tenantId(), InternalDtos.parseEnvironment(environment));
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/{environment}/delete")
    public WebhooksResponse delete(@AuthenticationPrincipal DashboardSession session, @PathVariable String environment) {
        Environment env = InternalDtos.parseEnvironment(environment);
        webhooks.delete(session.tenantId(), env);
        return response(session, env);
    }

    private WebhooksResponse response(DashboardSession session, Environment environment) {
        return new WebhooksResponse(
                webhooks.endpoint(session.tenantId(), environment).map(EndpointResponse::from).orElse(null),
                webhooks.deliveries(session.tenantId(), environment, DELIVERIES).stream()
                        .map(DeliveryResponse::from).toList());
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record UrlRequest(String url) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record WebhooksResponse(EndpointResponse endpoint, List<DeliveryResponse> deliveries) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record EndpointResponse(String url, String secret, Instant createdAt) {

        static EndpointResponse from(Endpoint endpoint) {
            return new EndpointResponse(endpoint.url(), endpoint.secret(), endpoint.createdAt());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record DeliveryResponse(UUID id, String eventType, UUID invoiceId, String status, int attempts,
            Integer lastStatusCode, String lastError, Instant createdAt, Instant deliveredAt) {

        static DeliveryResponse from(Delivery delivery) {
            return new DeliveryResponse(delivery.id(), delivery.eventType(), delivery.invoiceId(),
                    delivery.status().toLowerCase(Locale.ROOT), delivery.attempts(), delivery.lastStatusCode(),
                    delivery.lastError(), delivery.createdAt(), delivery.deliveredAt());
        }
    }
}
