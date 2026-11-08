package com.invoicing.support;

import java.io.StringWriter;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.openssl.jcajce.JcaPKCS8Generator;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

/** Certificados autofirmados generados al vuelo para los tests. */
public final class TestCredentials {

    public final KeyPair keys;
    public final X509Certificate certificate;

    private TestCredentials(KeyPair keys, X509Certificate certificate) {
        this.keys = keys;
        this.certificate = certificate;
    }

    public static TestCredentials valid() {
        return withValidity(Instant.now().minus(Duration.ofDays(1)), Instant.now().plus(Duration.ofDays(365)));
    }

    public static TestCredentials withValidity(Instant from, Instant until) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair keys = generator.generateKeyPair();
            X500Name name = new X500Name("CN=prueba, SERIALNUMBER=CUIT 20111111112");
            var holder = new JcaX509v3CertificateBuilder(
                    name, BigInteger.valueOf(System.nanoTime()), Date.from(from), Date.from(until), name, keys.getPublic())
                    .build(new JcaContentSignerBuilder("SHA256withRSA").build(keys.getPrivate()));
            return new TestCredentials(keys, new JcaX509CertificateConverter().getCertificate(holder));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public byte[] certificatePem() {
        return pem(certificate);
    }

    /** Formato tradicional de OpenSSL: BEGIN RSA PRIVATE KEY. */
    public byte[] pkcs1KeyPem() {
        return pem(keys.getPrivate());
    }

    /** Formato actual de OpenSSL: BEGIN PRIVATE KEY. */
    public byte[] pkcs8KeyPem() {
        try {
            return pem(new JcaPKCS8Generator((PrivateKey) keys.getPrivate(), null).generate());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] pem(Object object) {
        try (StringWriter output = new StringWriter(); JcaPEMWriter writer = new JcaPEMWriter(output)) {
            writer.writeObject(object);
            writer.flush();
            return output.toString().getBytes(StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
