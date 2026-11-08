package com.facturacion.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import com.facturacion.application.port.out.GeneradorSolicitudCertificadoPort.SolicitudGenerada;
import com.facturacion.application.port.out.ValidadorCertificadoPort.CertificadoInfo;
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

class GeneradorSolicitudCertificadoAdapterTest {

    private final GeneradorSolicitudCertificadoAdapter generador = new GeneradorSolicitudCertificadoAdapter();

    @Test
    void elCsrLlevaElSujetoQuePideLaAutoridadFiscalYEstaFirmado() throws Exception {
        SolicitudGenerada solicitud = generador.generar(20111111112L, "Mi Empresa SA", "fiskit");

        PKCS10CertificationRequest csr = leerCsr(solicitud.csrPem());
        X500Name sujeto = csr.getSubject();
        assertThat(valor(sujeto, BCStyle.C)).isEqualTo("AR");
        assertThat(valor(sujeto, BCStyle.O)).isEqualTo("Mi Empresa SA");
        assertThat(valor(sujeto, BCStyle.CN)).isEqualTo("fiskit");
        assertThat(valor(sujeto, BCStyle.SERIALNUMBER)).isEqualTo("CUIT 20111111112");
        assertThat(csr.isSignatureValid(new JcaContentVerifierProviderBuilder().build(csr.getSubjectPublicKeyInfo())))
                .isTrue();
        assertThat(new String(solicitud.clavePrivadaPem(), StandardCharsets.US_ASCII))
                .startsWith("-----BEGIN PRIVATE KEY-----");
    }

    /** Simula a la autoridad fiscal: firma el CSR con su propia CA y el resultado tiene que pasar nuestra validación. */
    @Test
    void elCertificadoEmitidoParaElCsrSeValidaConLaClaveGenerada() throws Exception {
        SolicitudGenerada solicitud = generador.generar(20111111112L, "Mi Empresa SA", "fiskit");
        PKCS10CertificationRequest csr = leerCsr(solicitud.csrPem());

        KeyPairGenerator generadorCa = KeyPairGenerator.getInstance("RSA");
        generadorCa.initialize(2048);
        KeyPair ca = generadorCa.generateKeyPair();
        Instant ahora = Instant.now();
        var certificado = new X509v3CertificateBuilder(new X500Name("CN=Autoridad de prueba"), BigInteger.TEN,
                Date.from(ahora.minus(Duration.ofMinutes(1))), Date.from(ahora.plus(Duration.ofDays(730))),
                csr.getSubject(), csr.getSubjectPublicKeyInfo())
                .build(new JcaContentSignerBuilder("SHA256withRSA").build(ca.getPrivate()));
        StringWriter pem = new StringWriter();
        try (JcaPEMWriter escritor = new JcaPEMWriter(pem)) {
            escritor.writeObject(certificado);
        }

        CertificadoInfo info = new ValidadorCertificadoAdapter(new PemCredentialReader(Clock.systemUTC()))
                .validar(pem.toString().getBytes(StandardCharsets.US_ASCII), solicitud.clavePrivadaPem());

        assertThat(info.cuit()).isEqualTo(20111111112L);
    }

    @Test
    void cadaPedidoTieneUnaClaveNueva() {
        assertThat(generador.generar(20111111112L, "A", "a").clavePrivadaPem())
                .isNotEqualTo(generador.generar(20111111112L, "A", "a").clavePrivadaPem());
    }

    private static PKCS10CertificationRequest leerCsr(byte[] pem) throws Exception {
        String texto = new String(pem, StandardCharsets.US_ASCII);
        assertThat(texto).startsWith("-----BEGIN CERTIFICATE REQUEST-----");
        try (PEMParser parser = new PEMParser(new StringReader(texto))) {
            return (PKCS10CertificationRequest) parser.readObject();
        }
    }

    private static String valor(X500Name nombre, org.bouncycastle.asn1.ASN1ObjectIdentifier campo) {
        return IETFUtils.valueToString(nombre.getRDNs(campo)[0].getFirst().getValue());
    }
}
