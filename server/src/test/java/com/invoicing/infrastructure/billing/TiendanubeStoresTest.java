package com.invoicing.infrastructure.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.port.out.SellerPaymentsPort.SellerPaymentsException;
import com.invoicing.application.port.out.StoreOrdersPort.StoreOrder;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class TiendanubeStoresTest {

    private final TiendanubeStores stores = new TiendanubeStores("https://api.test/2025-03", "51692", "app-secret",
            "https://api.fiskit.test/webhooks/tiendanube", "FisKit (test@example.com)", Clock.systemUTC());

    @Test
    void theSignatureIsTheHexHmacOfTheRawBodyWithTheAppSecret() throws Exception {
        byte[] body = "{\"store_id\":8501883,\"event\":\"order/paid\",\"id\":77}".getBytes(StandardCharsets.UTF_8);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("app-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = HexFormat.of().formatHex(mac.doFinal(body));

        assertThat(stores.validSignature(body, signature)).isTrue();
        assertThat(stores.validSignature(body, signature.toUpperCase())).isTrue();
        assertThat(stores.validSignature("{\"id\":78}".getBytes(StandardCharsets.UTF_8), signature)).isFalse();
        assertThat(stores.validSignature(body, null)).isFalse();
    }

    @Test
    void theTokenAnswerIsReadFromItsTextBecauseTiendanubeLabelsItAsHtml() {
        assertThat(TiendanubeStores.tokenAnswer("{\"access_token\":\"abc\",\"user_id\":8501883,\"scope\":\"read_orders\"}"))
                .containsEntry("access_token", "abc")
                .containsEntry("user_id", 8501883);
        assertThatThrownBy(() -> TiendanubeStores.tokenAnswer("<html>login</html>"))
                .isInstanceOf(SellerPaymentsException.class);
    }

    @Test
    void theInstallLinkCarriesTheAppAndTheState() {
        assertThat(stores.installUrl("abc.def")).isEqualTo("https://www.tiendanube.com/apps/51692/authorize?state=abc.def");
    }

    @Test
    void anOrderIsReadWithTheBuyerDocumentItemsAndPaymentDate() {
        StoreOrder order = TiendanubeStores.toOrder(Map.<String, Object>ofEntries(
                Map.entry("id", 1234567890123L), Map.entry("number", 101), Map.entry("payment_status", "paid"),
                Map.entry("total", "1210.00"), Map.entry("currency", "ARS"),
                Map.entry("contact_identification", "30712345671"), Map.entry("billing_document_type", "CUIT"),
                Map.entry("contact_email", "compras@acme.com"), Map.entry("contact_name", "ACME SA"),
                Map.entry("paid_at", "2026-11-11T12:00:00+0000"),
                Map.entry("products", List.of(Map.of("name", "Remera", "quantity", 2, "price", "605.00")))));

        assertThat(order.id()).isEqualTo("1234567890123");
        assertThat(order.number()).isEqualTo("101");
        assertThat(order.paid()).isTrue();
        assertThat(order.total()).isEqualByComparingTo("1210");
        assertThat(order.documentType()).isEqualTo("cuit");
        assertThat(order.documentNumber()).isEqualTo("30712345671");
        assertThat(order.email()).isEqualTo("compras@acme.com");
        assertThat(order.items()).singleElement().satisfies(item -> {
            assertThat(item.title()).isEqualTo("Remera");
            assertThat(item.quantity()).isEqualByComparingTo(new BigDecimal("2"));
        });
        assertThat(order.paidAt()).isEqualTo(Instant.parse("2026-11-11T12:00:00Z"));
    }

    @Test
    void aCancelledOrderIsUndoneEvenIfItsPaymentStaysPaid() {
        StoreOrder order = TiendanubeStores.toOrder(Map.of("id", 2, "payment_status", "paid", "status", "cancelled"));

        assertThat(order.cancelled()).isTrue();
        assertThat(order.paid()).isFalse();
        assertThat(order.undone()).isTrue();
    }

    @Test
    void theBuyerDocumentFallsBackToTheCustomer() {
        StoreOrder order = TiendanubeStores.toOrder(Map.of("id", 1, "payment_status", "refunded",
                "customer", Map.of("identification", "30111222", "email", "juan@example.com", "name", "Juan")));

        assertThat(order.undone()).isTrue();
        assertThat(order.documentNumber()).isEqualTo("30111222");
        assertThat(order.email()).isEqualTo("juan@example.com");
        assertThat(order.name()).isEqualTo("Juan");
    }
}
