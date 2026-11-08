package com.invoicing.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import com.invoicing.application.port.out.CertificateRequestGeneratorPort.GeneratedRequest;
import com.invoicing.application.port.out.CertificateValidatorPort.CertificateInfo;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.asn1.x500.style.IETFUtils;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import org.junit.jupiter.api.Test;

class CertificateRequestGeneratorAdapterTest {

    private final CertificateRequestGeneratorAdapter generator = new CertificateRequestGeneratorAdapter();

    @Test
    void csrHasTheSubjectTheAuthorityRequiresAndIsSigned() throws Exception {
        GeneratedRequest request = generator.generate(20111111112L, "Mi Empresa SA", "fiskit");

        PKCS10CertificationRequest csr = readCsr(request.csrPem());
        X500Name subject = csr.getSubject();
        assertThat(value(subject, BCStyle.C)).isEqualTo("AR");
        assertThat(value(subject, BCStyle.O)).isEqualTo("Mi Empresa SA");
        assertThat(value(subject, BCStyle.CN)).isEqualTo("fiskit");
        assertThat(value(subject, BCStyle.SERIALNUMBER)).isEqualTo("CUIT 20111111112");
        assertThat(csr.isSignatureValid(new JcaContentVerifierProviderBuilder().build(csr.getSubjectPublicKeyInfo())))
                .isTrue();
        assertThat(new String(request.privateKeyPem(), StandardCharsets.US_ASCII))
                .startsWith("-----BEGIN PRIVATE KEY-----");
    }

    /** Simula a la autoridad fiscal: firma el CSR con su propia CA y el resultado tiene que pasar nuestra validación. */
    @Test
    void certificateIssuedForTheCsrValidatesWithTheGeneratedKey() throws Exception {
        GeneratedRequest request = generator.generate(20111111112L, "Mi Empresa SA", "fiskit");
        PKCS10CertificationRequest csr = readCsr(request.csrPem());

        KeyPairGenerator caGenerator = KeyPairGenerator.getInstance("RSA");
        caGenerator.initialize(2048);
        KeyPair ca = caGenerator.generateKeyPair();
        Instant now = Instant.now();
        var certificate = new X509v3CertificateBuilder(new X500Name("CN=Autoridad de prueba"), BigInteger.TEN,
                Date.from(now.minus(Duration.ofMinutes(1))), Date.from(now.plus(Duration.ofDays(730))),
                csr.getSubject(), csr.getSubjectPublicKeyInfo())
                .build(new JcaContentSignerBuilder("SHA256withRSA").build(ca.getPrivate()));
        StringWriter pem = new StringWriter();
        try (JcaPEMWriter writer = new JcaPEMWriter(pem)) {
            writer.writeObject(certificate);
        }

        CertificateInfo info = new CertificateValidatorAdapter(new PemCredentialReader(Clock.systemUTC()))
                .validate(pem.toString().getBytes(StandardCharsets.US_ASCII), request.privateKeyPem());

        assertThat(info.cuit()).isEqualTo(20111111112L);
    }

    @Test
    void eachRequestHasANewKey() {
        assertThat(generator.generate(20111111112L, "A", "a").privateKeyPem())
                .isNotEqualTo(generator.generate(20111111112L, "A", "a").privateKeyPem());
    }

    private static PKCS10CertificationRequest readCsr(byte[] pem) throws Exception {
        String text = new String(pem, StandardCharsets.US_ASCII);
        assertThat(text).startsWith("-----BEGIN CERTIFICATE REQUEST-----");
        try (PEMParser parser = new PEMParser(new StringReader(text))) {
            return (PKCS10CertificationRequest) parser.readObject();
        }
    }

    private static String value(X500Name name, org.bouncycastle.asn1.ASN1ObjectIdentifier field) {
        return IETFUtils.valueToString(name.getRDNs(field)[0].getFirst().getValue());
    }
}
