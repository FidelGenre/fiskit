package com.invoicing.infrastructure.persistence.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.invoicing.application.port.in.ManageCredentialsUseCase.CredentialSummary;
import com.invoicing.application.port.out.CertificateValidatorPort.CertificateInfo;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.CredentialRepository;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.support.PostgresIntegrationTest;
import com.invoicing.support.TestCredentials;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

/** A company connected by delegation signs with the platform company's own certificate. */
@SpringBootTest
@TestPropertySource(properties = "app.delegation.tenant-id=" + CredentialDelegationIT.PLATFORM)
class CredentialDelegationIT extends PostgresIntegrationTest {

    static final String PLATFORM = "0b0b0b0b-0000-4000-8000-000000000001";
    private static final long PLATFORM_CUIT = 20458475971L;

    @Autowired
    private CredentialRepository repository;

    @Autowired
    private CredentialPort credentials;

    @Test
    void aDelegatedCredentialUsesThePlatformCertificateAndTheCompanyCuit() throws Exception {
        UUID platform = UUID.fromString(PLATFORM);
        UUID company = UUID.randomUUID();
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO tenants (id, legal_name, contact_email) VALUES ('%s', 'Platform', 'p@p')
                    ON CONFLICT DO NOTHING""".formatted(platform));
            statement.execute("INSERT INTO tenants (id, legal_name, contact_email) VALUES ('%s', 'Acme', 'a@a')"
                    .formatted(company));
        }
        TestCredentials certificate = TestCredentials.valid();
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        repository.register(platform, Environment.LIVE, PLATFORM_CUIT, certificate.certificatePem(),
                certificate.pkcs8KeyPem(), new CertificateInfo(PLATFORM_CUIT, now, now.plus(365, ChronoUnit.DAYS),
                        new byte[32]));

        CredentialSummary saved = repository.registerDelegated(company, Environment.LIVE, 20111111112L);

        assertThat(saved.delegated()).isTrue();
        assertThat(saved.validUntil()).isNull();
        assertThat(credentials.delegateCuit(Environment.LIVE)).contains(PLATFORM_CUIT);
        assertThat(credentials.delegateCuit(Environment.TEST)).isEmpty();

        DecryptedCredential active = credentials.getActive(company, Environment.LIVE);
        assertThat(active.delegated()).isTrue();
        assertThat(active.cuit()).isEqualTo(20111111112L);
        assertThat(active.id()).isEqualTo(saved.id());
        assertThat(active.ticketHolder().cuit()).isEqualTo(PLATFORM_CUIT);
        assertThat(active.certificatePem()).isEqualTo(certificate.certificatePem());

        // Delegating again replaces the previous one
        CredentialSummary again = repository.registerDelegated(company, Environment.LIVE, 20111111112L);
        assertThat(repository.list(company)).extracting(CredentialSummary::status)
                .containsExactlyInAnyOrder("ACTIVE", "REPLACED");
        assertThat(credentials.getActive(company, Environment.LIVE).id()).isEqualTo(again.id());
    }
}
