package com.invoicing.infrastructure.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.usecase.ManageWebhooksService;
import com.invoicing.domain.invoice.InvoiceStatus;
import org.junit.jupiter.api.Test;

class WebhookEventsTest {

    @Test
    void theSignatureMatchesTheStandardWebhooksExample() {
        // Example from the Standard Webhooks specification
        String signature = WebhookEvents.sign("whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw",
                "msg_p5jXN8AQM9LWM0D4loKWxJek", 1614265330, "{\"test\": 2432232314}");

        assertThat(signature).isEqualTo("v1,g0hM9SsE+OTPJTGt/tmIKtSyZlE3uFJELVlNIOLJ1OE=");
    }

    @Test
    void newSecretsAreRandomAndUsable() {
        String secret = WebhookEvents.newSecret();

        assertThat(secret).startsWith("whsec_").isNotEqualTo(WebhookEvents.newSecret());
        assertThat(WebhookEvents.sign(secret, "evt_1", 1, "{}")).startsWith("v1,");
    }

    @Test
    void onlyFinalStatusesProduceEvents() {
        assertThat(WebhookEvents.typeFor(InvoiceStatus.AUTHORIZED)).hasValue("invoice.authorized");
        assertThat(WebhookEvents.typeFor(InvoiceStatus.REJECTED)).hasValue("invoice.rejected");
        assertThat(WebhookEvents.typeFor(InvoiceStatus.FAILED)).hasValue("invoice.failed");
        assertThat(WebhookEvents.typeFor(InvoiceStatus.PENDING)).isEmpty();
        assertThat(WebhookEvents.typeFor(InvoiceStatus.RECONCILING)).isEmpty();
    }

    @Test
    void endpointsMustBeHttpsToAPublicAddress() {
        ManageWebhooksService service = new ManageWebhooksService(null);
        for (String url : new String[] {"http://example.com/hook", "https://localhost/hook", "https://127.0.0.1/hook",
                "https://10.0.0.5/hook", "https://192.168.1.10/hook", "https://169.254.169.254/latest",
                "https://[::1]/hook", "https://user:pass@example.com/hook", "not a url", ""}) {
            assertThatThrownBy(() -> service.save(null, null, url)).as(url).isInstanceOf(InvalidDataException.class);
        }
        assertThat(ManageWebhooksService.isPublicHost("8.8.8.8")).isTrue();
    }
}
