package com.invoicing.infrastructure.authority.wsaa;

import static com.invoicing.application.port.out.AuthorityAuthenticationException.Reason.INVALID_CREDENTIAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.infrastructure.crypto.PemCredentialReader;
import com.invoicing.support.TestCredentials;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SignerServiceTest {

    private static final String XML = "<loginTicketRequest version=\"1.0\"><service>wsfe</service></loginTicketRequest>";
    private static final TestCredentials CREDENTIALS = TestCredentials.valid();

    private final SignerService signer = signerWith("SHA256withRSA");

    @ParameterizedTest
    @ValueSource(strings = {"pkcs1", "pkcs8"})
    void generatesAVerifiableCmsWithContentAndCertificate(String format) throws Exception {
        byte[] key = format.equals("pkcs1") ? CREDENTIALS.pkcs1KeyPem() : CREDENTIALS.pkcs8KeyPem();

        CMSSignedData cms = new CMSSignedData(
                Base64.getDecoder().decode(signer.sign(CREDENTIALS.certificatePem(), key, XML)));

        ByteArrayOutputStream content = new ByteArrayOutputStream();
        cms.getSignedContent().write(content);
        assertThat(content.toString(StandardCharsets.UTF_8)).isEqualTo(XML);

        var certificates = cms.getCertificates().getMatches(null);
        assertThat(certificates).hasSize(1);
        X509CertificateHolder certificate = (X509CertificateHolder) certificates.iterator().next();

        SignerInformation signature = cms.getSignerInfos().getSigners().iterator().next();
        assertThat(signature.verify(new JcaSimpleSignerInfoVerifierBuilder()
                .setProvider(PemCredentialReader.BOUNCY_CASTLE)
                .build(certificate)))
                .isTrue();
    }

    @Test
    void allowsConfiguringSha1AsTheSpecSays() throws Exception {
        CMSSignedData cms = new CMSSignedData(Base64.getDecoder().decode(signerWith("SHA1withRSA")
                .sign(CREDENTIALS.certificatePem(), CREDENTIALS.pkcs8KeyPem(), XML)));

        assertThat(cms.getSignerInfos().getSigners().iterator().next().getDigestAlgOID())
                .isEqualTo("1.3.14.3.2.26");
    }

    @Test
    void rejectsAKeyFromAnotherCertificate() {
        byte[] otherKey = TestCredentials.valid().pkcs8KeyPem();

        assertInvalidCredential(CREDENTIALS.certificatePem(), otherKey, "no corresponde al certificado");
    }

    @Test
    void rejectsAnExpiredCertificate() {
        TestCredentials expired = TestCredentials.withValidity(
                Instant.now().minus(Duration.ofDays(30)), Instant.now().minus(Duration.ofDays(1)));

        assertInvalidCredential(expired.certificatePem(), expired.pkcs8KeyPem(), "venció");
    }

    @Test
    void rejectsNonPemFiles() {
        byte[] garbage = "no es un pem".getBytes(StandardCharsets.UTF_8);

        assertInvalidCredential(garbage, CREDENTIALS.pkcs8KeyPem(), "certificado");
        assertInvalidCredential(CREDENTIALS.certificatePem(), garbage, "clave privada");
    }

    @Test
    void rejectsAKeyWithPassphrase() {
        byte[] encrypted = """
                -----BEGIN RSA PRIVATE KEY-----
                Proc-Type: 4,ENCRYPTED
                DEK-Info: AES-128-CBC,00000000000000000000000000000000

                AAAA
                -----END RSA PRIVATE KEY-----
                """.getBytes(StandardCharsets.UTF_8);

        assertInvalidCredential(CREDENTIALS.certificatePem(), encrypted, "passphrase");
    }

    private void assertInvalidCredential(byte[] certificate, byte[] key, String message) {
        assertThatThrownBy(() -> signer.sign(certificate, key, XML))
                .isInstanceOfSatisfying(AuthorityAuthenticationException.class,
                        e -> assertThat(e.reason()).isEqualTo(INVALID_CREDENTIAL))
                .hasMessageContaining(message);
    }

    private static SignerService signerWith(String algorithm) {
        return new SignerService(
                new PemCredentialReader(Clock.systemUTC()),
                WsaaTestProperties.withAlgorithm(algorithm));
    }
}
