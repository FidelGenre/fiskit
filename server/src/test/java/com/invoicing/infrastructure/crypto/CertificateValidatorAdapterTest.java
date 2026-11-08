package com.invoicing.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.out.CertificateValidatorPort.CertificateInfo;
import com.invoicing.support.TestCredentials;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CertificateValidatorAdapterTest {

    private static final TestCredentials CREDENTIALS = TestCredentials.valid();

    private final CertificateValidatorAdapter validator =
            new CertificateValidatorAdapter(new PemCredentialReader(Clock.systemUTC()));

    @Test
    void extractsTheCuitFromSerialNumberAndTheValidity() {
        CertificateInfo info = validator.validate(CREDENTIALS.certificatePem(), CREDENTIALS.pkcs8KeyPem());

        assertThat(info.cuit()).isEqualTo(20111111112L);
        assertThat(info.validUntil()).isAfter(Instant.now());
        assertThat(info.sha256()).hasSize(32);
    }

    @Test
    void reportsWhichFileIsInvalid() {
        byte[] garbage = "x".getBytes(StandardCharsets.UTF_8);
        TestCredentials expired = TestCredentials.withValidity(
                Instant.now().minus(Duration.ofDays(9)), Instant.now().minus(Duration.ofDays(1)));

        assertField(garbage, CREDENTIALS.pkcs8KeyPem(), "certificate");
        assertField(expired.certificatePem(), expired.pkcs8KeyPem(), "certificate");
        assertField(CREDENTIALS.certificatePem(), garbage, "private_key");
        assertField(CREDENTIALS.certificatePem(), TestCredentials.valid().pkcs8KeyPem(), "private_key");
    }

    private void assertField(byte[] certificate, byte[] key, String field) {
        assertThatThrownBy(() -> validator.validate(certificate, key))
                .isInstanceOfSatisfying(InvalidDataException.class, e -> assertThat(e.field()).isEqualTo(field));
    }
}
