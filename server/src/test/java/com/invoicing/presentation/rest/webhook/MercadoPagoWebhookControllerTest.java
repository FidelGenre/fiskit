package com.invoicing.presentation.rest.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.invoicing.application.port.in.ManageBillingUseCase;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class MercadoPagoWebhookControllerTest {

    private static final String SECRET = "webhook-secret";
    private static final long NOW = 1_794_000_000L;

    private final MercadoPagoWebhookController controller =
            new MercadoPagoWebhookController(mock(ManageBillingUseCase.class), SECRET);

    @Test
    void acceptsTheSignatureMercadoPagoComputes() throws Exception {
        String v1 = hmac("id:123456;request-id:req-1;ts:" + NOW + ";");

        assertThat(controller.validSignature("ts=" + NOW + ",v1=" + v1, "req-1", "123456", NOW)).isTrue();
    }

    @Test
    void rejectsAnotherIdAnOldSignatureOrGarbage() throws Exception {
        String v1 = hmac("id:123456;request-id:req-1;ts:" + NOW + ";");

        assertThat(controller.validSignature("ts=" + NOW + ",v1=" + v1, "req-1", "999", NOW)).isFalse();
        assertThat(controller.validSignature("ts=" + NOW + ",v1=" + v1, "req-1", "123456", NOW + 3600)).isFalse();
        assertThat(controller.validSignature("ts=" + NOW + ",v1=zz", "req-1", "123456", NOW)).isFalse();
        assertThat(controller.validSignature(null, "req-1", "123456", NOW)).isFalse();
    }

    @Test
    void alphanumericIdsAreSignedInLowercase() throws Exception {
        String v1 = hmac("id:abc123;request-id:req-1;ts:" + NOW + ";");

        assertThat(controller.validSignature("ts=" + NOW + ",v1=" + v1, "req-1", "ABC123", NOW)).isTrue();
    }

    @Test
    void acceptsEitherOfSeveralSecrets() throws Exception {
        var both = new MercadoPagoWebhookController(mock(ManageBillingUseCase.class), "other-secret, " + SECRET);
        String v1 = hmac("id:123456;request-id:req-1;ts:" + NOW + ";");

        assertThat(both.validSignature("ts=" + NOW + ",v1=" + v1, "req-1", "123456", NOW)).isTrue();
    }

    private static String hmac(String manifest) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8)));
    }
}
