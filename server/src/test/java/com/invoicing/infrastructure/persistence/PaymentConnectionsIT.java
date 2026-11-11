package com.invoicing.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.invoicing.application.port.out.PaymentConnectionRepository;
import com.invoicing.application.port.out.PaymentConnectionRepository.Settings;
import com.invoicing.application.port.out.StoreConnectionRepository;
import com.invoicing.application.port.out.SellerPaymentsPort.Tokens;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.InvoiceConcept;
import com.invoicing.domain.invoice.VatRateKind;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.support.PostgresIntegrationTest;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class PaymentConnectionsIT extends PostgresIntegrationTest {

    @Autowired
    private PaymentConnectionRepository connections;

    @Autowired
    private StoreConnectionRepository stores;

    @Test
    void tokensAreStoredEncryptedAndTheConnectionIsFoundByItsAccount() throws Exception {
        UUID tenantId = UUID.randomUUID();
        String account = "acc-" + UUID.randomUUID();
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO tenants (id, legal_name, contact_email) VALUES ('%s', 'T', 't@t')".formatted(tenantId));
        }
        Instant expires = Instant.now().plus(180, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MICROS);

        connections.save(tenantId, Environment.LIVE, new Tokens(account, "APP_USR-secret-access", "TG-secret-refresh", expires));

        var found = connections.findByAccount(account).orElseThrow();
        assertThat(found.tenantId()).isEqualTo(tenantId);
        assertThat(found.tokens().accessToken()).isEqualTo("APP_USR-secret-access");
        assertThat(found.tokens().refreshToken()).isEqualTo("TG-secret-refresh");
        assertThat(found.tokens().expiresAt()).isEqualTo(expires);
        assertThat(found.settings()).isEqualTo(Settings.DEFAULT);
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement();
                ResultSet row = statement.executeQuery(
                        "SELECT encode(access_token_ciphertext, 'escape') FROM payment_connections WHERE tenant_id = '%s'"
                                .formatted(tenantId))) {
            row.next();
            assertThat(row.getString(1)).doesNotContain("APP_USR-secret-access");
        }

        Settings invoiceB = new Settings(VoucherKind.INVOICE_B, VatRateKind.VAT_10_5, InvoiceConcept.SERVICES, false, false);
        connections.updateSettings(tenantId, Environment.TEST, invoiceB);
        connections.updateTokens(tenantId, new Tokens(account, "APP_USR-new", "TG-new", null));
        var updated = connections.find(tenantId).orElseThrow();
        assertThat(updated.settings()).isEqualTo(invoiceB);
        assertThat(updated.environment()).isEqualTo(Environment.TEST);
        assertThat(updated.tokens().accessToken()).isEqualTo("APP_USR-new");

        connections.delete(tenantId);
        assertThat(connections.find(tenantId)).isEmpty();
    }

    @Test
    void storeTokensWithoutRefreshOrExpiryAreSavedApartFromThePaymentConnection() throws Exception {
        UUID tenantId = UUID.randomUUID();
        String account = String.valueOf(System.nanoTime() % 100_000_000);
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO tenants (id, legal_name, contact_email) VALUES ('%s', 'T', 't@t')".formatted(tenantId));
        }

        stores.save(tenantId, Environment.TEST, new Tokens(account, "tn-access", null, null));

        var found = stores.findByAccount(account).orElseThrow();
        assertThat(found.tokens().accessToken()).isEqualTo("tn-access");
        assertThat(found.tokens().refreshToken()).isNull();
        assertThat(connections.find(tenantId)).isEmpty();
        stores.delete(tenantId);
    }
}
