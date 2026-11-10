package com.invoicing.infrastructure.webhook;

import com.invoicing.application.usecase.ManageWebhooksService;
import com.invoicing.infrastructure.webhook.WebhookJdbcRepository.Pending;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Delivers queued webhook events every few seconds: a POST with the JSON event, signed per Standard
 * Webhooks. Any 2xx answer counts as delivered; otherwise it is retried, spaced, for about a day. Safe
 * to run on several servers at once: each delivery is claimed by only one.
 */
@Component
public class WebhookSender {

    static final int MAX_ATTEMPTS = 10;
    private static final int BATCH = 20;
    private static final Duration LEASE = Duration.ofMinutes(2);
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final List<Duration> BACKOFF = List.of(Duration.ofSeconds(30), Duration.ofMinutes(2),
            Duration.ofMinutes(10), Duration.ofMinutes(30), Duration.ofHours(1), Duration.ofHours(2),
            Duration.ofHours(4), Duration.ofHours(6), Duration.ofHours(8));
    private static final Duration RETENTION = Duration.ofDays(30);
    private static final Logger log = LoggerFactory.getLogger(WebhookSender.class);

    private final WebhookJdbcRepository deliveries;
    private final Clock clock;
    private final String userAgent;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public WebhookSender(WebhookJdbcRepository deliveries, Clock clock,
            @Value("${app.product-name:Invoicing}") String productName) {
        this.deliveries = deliveries;
        this.clock = clock;
        this.userAgent = productName.replaceAll("\\s+", "") + "-Webhooks/1.0";
    }

    @Scheduled(fixedDelayString = "${app.webhooks.send-interval:PT5S}",
            initialDelayString = "${app.webhooks.send-interval:PT5S}")
    public void sendPending() {
        for (Pending delivery : deliveries.claim(BATCH, LEASE)) {
            send(delivery);
        }
    }

    @Scheduled(fixedDelayString = "PT24H", initialDelayString = "PT2H")
    void clean() {
        deliveries.deleteOlderThan(clock.instant().minus(RETENTION));
    }

    void send(Pending delivery) {
        URI uri = URI.create(delivery.url());
        // Checked again on every send: the name may now point somewhere else
        if (!ManageWebhooksService.isPublicHost(uri.getHost())) {
            deliveries.markFailed(delivery.id(), null, "The address is not public");
            return;
        }
        String messageId = "evt_" + delivery.id().toString().replace("-", "");
        long timestamp = clock.instant().getEpochSecond();
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json")
                .header("User-Agent", userAgent)
                .header("webhook-id", messageId)
                .header("webhook-timestamp", Long.toString(timestamp))
                .header("webhook-signature", WebhookEvents.sign(delivery.secret(), messageId, timestamp, delivery.payload()))
                .POST(HttpRequest.BodyPublishers.ofString(delivery.payload()))
                .build();
        try {
            HttpResponse<Void> response = http.send(request, HttpResponse.BodyHandlers.discarding());
            int code = response.statusCode();
            if (code >= 200 && code < 300) {
                deliveries.markDelivered(delivery.id(), code);
            } else {
                failure(delivery, code, "HTTP " + code);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            failure(delivery, null, "Interrupted");
        } catch (Exception e) {
            failure(delivery, null, e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : ": " + e.getMessage()));
        }
    }

    private void failure(Pending delivery, Integer code, String error) {
        String trimmed = error.length() > 300 ? error.substring(0, 300) : error;
        if (delivery.attempt() >= MAX_ATTEMPTS) {
            log.warn("Webhook {} failed after {} attempts: {}", delivery.id(), delivery.attempt(), trimmed);
            deliveries.markFailed(delivery.id(), code, trimmed);
            return;
        }
        Duration wait = BACKOFF.get(Math.min(delivery.attempt() - 1, BACKOFF.size() - 1));
        deliveries.reschedule(delivery.id(), clock.instant().plus(wait), code, trimmed);
    }
}
