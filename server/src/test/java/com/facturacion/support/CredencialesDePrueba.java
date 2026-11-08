package com.facturacion.support;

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
public final class CredencialesDePrueba {

    public final KeyPair claves;
    public final X509Certificate certificado;

    private CredencialesDePrueba(KeyPair claves, X509Certificate certificado) {
        this.claves = claves;
        this.certificado = certificado;
    }

    public static CredencialesDePrueba vigentes() {
        return conVigencia(Instant.now().minus(Duration.ofDays(1)), Instant.now().plus(Duration.ofDays(365)));
    }

    public static CredencialesDePrueba conVigencia(Instant desde, Instant hasta) {
        try {
            KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
            generador.initialize(2048);
            KeyPair claves = generador.generateKeyPair();
            X500Name nombre = new X500Name("CN=prueba, SERIALNUMBER=CUIT 20111111112");
            var holder = new JcaX509v3CertificateBuilder(
                    nombre, BigInteger.valueOf(System.nanoTime()), Date.from(desde), Date.from(hasta), nombre, claves.getPublic())
                    .build(new JcaContentSignerBuilder("SHA256withRSA").build(claves.getPrivate()));
            return new CredencialesDePrueba(claves, new JcaX509CertificateConverter().getCertificate(holder));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public byte[] certificadoPem() {
        return pem(certificado);
    }

    /** Formato tradicional de OpenSSL: BEGIN RSA PRIVATE KEY. */
    public byte[] clavePkcs1Pem() {
        return pem(claves.getPrivate());
    }

    /** Formato actual de OpenSSL: BEGIN PRIVATE KEY. */
    public byte[] clavePkcs8Pem() {
        try {
            return pem(new JcaPKCS8Generator((PrivateKey) claves.getPrivate(), null).generate());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] pem(Object objeto) {
        try (StringWriter salida = new StringWriter(); JcaPEMWriter escritor = new JcaPEMWriter(salida)) {
            escritor.writeObject(objeto);
            escritor.flush();
            return salida.toString().getBytes(StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
