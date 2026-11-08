package com.facturacion.infrastructure.autoridad.wsaa;

import static com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo.CREDENCIAL_INVALIDA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.infrastructure.crypto.PemCredentialReader;
import com.facturacion.support.CredencialesDePrueba;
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
    private static final CredencialesDePrueba CREDENCIALES = CredencialesDePrueba.vigentes();

    private final SignerService signer = signerCon("SHA256withRSA");

    @ParameterizedTest
    @ValueSource(strings = {"pkcs1", "pkcs8"})
    void generaUnCmsVerificableConContenidoYCertificado(String formato) throws Exception {
        byte[] clave = formato.equals("pkcs1") ? CREDENCIALES.clavePkcs1Pem() : CREDENCIALES.clavePkcs8Pem();

        CMSSignedData cms = new CMSSignedData(
                Base64.getDecoder().decode(signer.firmar(CREDENCIALES.certificadoPem(), clave, XML)));

        ByteArrayOutputStream contenido = new ByteArrayOutputStream();
        cms.getSignedContent().write(contenido);
        assertThat(contenido.toString(StandardCharsets.UTF_8)).isEqualTo(XML);

        var certificados = cms.getCertificates().getMatches(null);
        assertThat(certificados).hasSize(1);
        X509CertificateHolder certificado = (X509CertificateHolder) certificados.iterator().next();

        SignerInformation firma = cms.getSignerInfos().getSigners().iterator().next();
        assertThat(firma.verify(new JcaSimpleSignerInfoVerifierBuilder()
                .setProvider(PemCredentialReader.BOUNCY_CASTLE)
                .build(certificado)))
                .isTrue();
    }

    @Test
    void permiteConfigurarSha1ComoIndicaLaEspecificacion() throws Exception {
        CMSSignedData cms = new CMSSignedData(Base64.getDecoder().decode(signerCon("SHA1withRSA")
                .firmar(CREDENCIALES.certificadoPem(), CREDENCIALES.clavePkcs8Pem(), XML)));

        assertThat(cms.getSignerInfos().getSigners().iterator().next().getDigestAlgOID())
                .isEqualTo("1.3.14.3.2.26");
    }

    @Test
    void rechazaUnaClaveDeOtroCertificado() {
        byte[] otraClave = CredencialesDePrueba.vigentes().clavePkcs8Pem();

        assertCredencialInvalida(CREDENCIALES.certificadoPem(), otraClave, "no corresponde al certificado");
    }

    @Test
    void rechazaUnCertificadoVencido() {
        CredencialesDePrueba vencidas = CredencialesDePrueba.conVigencia(
                Instant.now().minus(Duration.ofDays(30)), Instant.now().minus(Duration.ofDays(1)));

        assertCredencialInvalida(vencidas.certificadoPem(), vencidas.clavePkcs8Pem(), "venció");
    }

    @Test
    void rechazaArchivosQueNoSonPem() {
        byte[] basura = "no es un pem".getBytes(StandardCharsets.UTF_8);

        assertCredencialInvalida(basura, CREDENCIALES.clavePkcs8Pem(), "certificado");
        assertCredencialInvalida(CREDENCIALES.certificadoPem(), basura, "clave privada");
    }

    @Test
    void rechazaUnaClaveConPassphrase() {
        byte[] cifrada = """
                -----BEGIN RSA PRIVATE KEY-----
                Proc-Type: 4,ENCRYPTED
                DEK-Info: AES-128-CBC,00000000000000000000000000000000

                AAAA
                -----END RSA PRIVATE KEY-----
                """.getBytes(StandardCharsets.UTF_8);

        assertCredencialInvalida(CREDENCIALES.certificadoPem(), cifrada, "passphrase");
    }

    private void assertCredencialInvalida(byte[] certificado, byte[] clave, String mensaje) {
        assertThatThrownBy(() -> signer.firmar(certificado, clave, XML))
                .isInstanceOfSatisfying(AutenticacionAutoridadException.class,
                        e -> assertThat(e.motivo()).isEqualTo(CREDENCIAL_INVALIDA))
                .hasMessageContaining(mensaje);
    }

    private static SignerService signerCon(String algoritmo) {
        return new SignerService(
                new PemCredentialReader(Clock.systemUTC()),
                WsaaTestProperties.conAlgoritmo(algoritmo));
    }
}
