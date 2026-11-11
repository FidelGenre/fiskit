package com.invoicing.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.invoicing.application.port.out.PlatformRepository;
import com.invoicing.support.PostgresIntegrationTest;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class PlatformLiveIT extends PostgresIntegrationTest {

    @Autowired
    private PlatformRepository platform;

    @Test
    void theAdminSeesInvoicesHealthAndExpiringCertificatesOfEveryCompany() throws Exception {
        UUID tenant = UUID.randomUUID();
        UUID credential = UUID.randomUUID();
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO tenants (id, legal_name, contact_email) VALUES ('%s', 'Live SA', 'l@l')"
                    .formatted(tenant));
            statement.execute("""
                    INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                        certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id, certificate_sha256,
                        valid_from, valid_until)
                    VALUES ('%s', '%s', 'LIVE', '\\x00', '\\x02', '\\x00', '\\x00', '\\x00', 'k', '\\x00',
                        now() - interval '1 year', now() + interval '10 days')
                    """.formatted(credential, tenant));
            statement.execute("""
                    INSERT INTO invoices (tenant_id, credential_id, environment, issuer_cuit_hash, idempotency_key,
                        request_hash, point_of_sale, voucher_type, voucher_date, concept, receiver_doc_type,
                        receiver_doc_number, receiver_vat_condition_id, currency_id, exchange_rate, total_amount,
                        request_payload, status, authority_errors)
                    VALUES ('%s', '%s', 'LIVE', '\\x02', 'mp:123', '\\x00', 1, 11, current_date, 1, 99, 0, 5,
                        'PES', 1, 10, '{}', 'REJECTED', '[{"code": 10013, "message": "Documento inválido"}]')
                    """.formatted(tenant, credential));
        }

        var recent = platform.recentInvoices(500);
        assertThat(recent).filteredOn(invoice -> invoice.companyId().equals(tenant)).singleElement()
                .satisfies(invoice -> {
                    assertThat(invoice.companyName()).isEqualTo("Live SA");
                    assertThat(invoice.origin()).isEqualTo("mercadopago");
                    assertThat(invoice.status()).isEqualTo("REJECTED");
                    assertThat(invoice.error()).isEqualTo("Documento inválido");
                });
        assertThat(platform.health(Instant.now().minus(1, ChronoUnit.HOURS)).rejected()).isGreaterThanOrEqualTo(1);
        assertThat(platform.expiringCertificates(Instant.now().plus(30, ChronoUnit.DAYS)))
                .anySatisfy(certificate -> assertThat(certificate.companyName()).isEqualTo("Live SA"));
    }
}
