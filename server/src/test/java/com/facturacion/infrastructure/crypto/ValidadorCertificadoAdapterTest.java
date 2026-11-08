package com.facturacion.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.out.ValidadorCertificadoPort.CertificadoInfo;
import com.facturacion.support.CredencialesDePrueba;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ValidadorCertificadoAdapterTest {

    private static final CredencialesDePrueba CREDENCIALES = CredencialesDePrueba.vigentes();

    private final ValidadorCertificadoAdapter validador =
            new ValidadorCertificadoAdapter(new PemCredentialReader(Clock.systemUTC()));

    @Test
    void extraeElCuitDelSerialNumberYLaVigencia() {
        CertificadoInfo info = validador.validar(CREDENCIALES.certificadoPem(), CREDENCIALES.clavePkcs8Pem());

        assertThat(info.cuit()).isEqualTo(20111111112L);
        assertThat(info.validoHasta()).isAfter(Instant.now());
        assertThat(info.sha256()).hasSize(32);
    }

    @Test
    void indicaQueArchivoEsInvalido() {
        byte[] basura = "x".getBytes(StandardCharsets.UTF_8);
        CredencialesDePrueba vencidas = CredencialesDePrueba.conVigencia(
                Instant.now().minus(Duration.ofDays(9)), Instant.now().minus(Duration.ofDays(1)));

        assertCampo(basura, CREDENCIALES.clavePkcs8Pem(), "certificate");
        assertCampo(vencidas.certificadoPem(), vencidas.clavePkcs8Pem(), "certificate");
        assertCampo(CREDENCIALES.certificadoPem(), basura, "private_key");
        assertCampo(CREDENCIALES.certificadoPem(), CredencialesDePrueba.vigentes().clavePkcs8Pem(), "private_key");
    }

    private void assertCampo(byte[] certificado, byte[] clave, String campo) {
        assertThatThrownBy(() -> validador.validar(certificado, clave))
                .isInstanceOfSatisfying(DatosInvalidosException.class, e -> assertThat(e.campo()).isEqualTo(campo));
    }
}
