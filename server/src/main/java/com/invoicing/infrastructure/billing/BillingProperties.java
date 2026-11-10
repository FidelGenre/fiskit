package com.invoicing.infrastructure.billing;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Online payments with Mercado Pago.
 *
 * @param accessToken seller access token; empty turns online payments off
 * @param webhookSecret secret of the webhook signature (x-signature); empty skips the check. That is safe
 *     because every notification is read back from the API, but it should be set in production
 * @param notificationUrl public URL of the webhook endpoint
 * @param priceStarter monthly price in pesos of the Starter plan
 * @param pricePro monthly price in pesos of the Pro plan
 * @param extraStarter price in pesos of each live invoice past the Starter quota
 * @param extraPro price in pesos of each live invoice past the Pro quota
 */
@Validated
@ConfigurationProperties("app.billing")
public record BillingProperties(
        String accessToken,
        String webhookSecret,
        String notificationUrl,
        @NotNull @DefaultValue(MercadoPagoGateway.DEFAULT_URL) String apiUrl,
        @NotNull @Positive @DefaultValue("13000") BigDecimal priceStarter,
        @NotNull @Positive @DefaultValue("30000") BigDecimal pricePro,
        @NotNull @Positive @DefaultValue("30") BigDecimal extraStarter,
        @NotNull @Positive @DefaultValue("15") BigDecimal extraPro) {

    public boolean enabled() {
        return accessToken != null && !accessToken.isBlank();
    }

    /** Never prints the secrets. */
    @Override
    public String toString() {
        return "BillingProperties[enabled=" + enabled() + ", priceStarter=" + priceStarter + ", pricePro="
                + pricePro + "]";
    }
}
