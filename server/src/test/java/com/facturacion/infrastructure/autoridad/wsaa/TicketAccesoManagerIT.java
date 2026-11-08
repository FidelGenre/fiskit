package com.facturacion.infrastructure.autoridad.wsaa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.ServicioAutoridad;
import com.facturacion.domain.certificado.TicketAcceso;
import com.facturacion.support.CredencialesDePrueba;
import com.facturacion.support.PostgresIntegrationTest;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class TicketAccesoManagerIT extends PostgresIntegrationTest {

    private static final CredencialesDePrueba CERTIFICADO = CredencialesDePrueba.vigentes();
    private static final Instant INICIO = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    @Autowired
    private TicketAccesoManager manager;

    @MockitoBean
    private WsaaSoapClient client;

    @MockitoBean
    private Clock clock;

    private CredencialDescifrada credencial;

    @BeforeEach
    void prepararCredencial() throws SQLException {
        relojEn(INICIO);
        UUID tenantId = UUID.randomUUID();
        UUID credencialId = UUID.randomUUID();
        try (Connection conexion = conexionAdmin(); Statement sentencia = conexion.createStatement()) {
            sentencia.execute("INSERT INTO tenants (id, legal_name, contact_email) VALUES ('%s', 'T', 't@t')"
                    .formatted(tenantId));
            sentencia.execute("""
                    INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                        certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id, certificate_sha256,
                        valid_from, valid_until)
                    VALUES ('%s', '%s', 'TEST', '\\x00', '\\x01', '\\x00', '\\x00', '\\x00', 'k', '\\x00',
                        now(), now() + interval '1 year')
                    """.formatted(credencialId, tenantId));
        }
        credencial = new CredencialDescifrada(credencialId, tenantId, Ambiente.TEST, 20111111112L,
                CERTIFICADO.certificadoPem(), CERTIFICADO.clavePkcs8Pem(), new byte[32]);
    }

    @Test
    void pideElTicketUnaVezYLoReutilizaMientrasEstaVigente() throws Exception {
        autoridadEmite("TOKEN-SECRETO", "SIGN-SECRETO", INICIO);

        TicketAcceso primero = obtener();
        relojEn(INICIO.plus(Duration.ofHours(11)));
        TicketAcceso segundo = obtener();

        assertThat(primero.token()).isEqualTo("TOKEN-SECRETO");
        assertThat(segundo.sign()).isEqualTo("SIGN-SECRETO");
        assertThat(segundo.expiraEn()).isEqualTo(primero.expiraEn());
        verify(client, times(1)).loginCms(any(), anyString());
    }

    @Test
    void guardaTokenYSignCifrados() throws Exception {
        autoridadEmite("TOKEN-SECRETO", "SIGN-SECRETO", INICIO);

        obtener();

        try (Connection conexion = conexionAdmin();
                PreparedStatement consulta = conexion.prepareStatement(
                        "SELECT token_ciphertext, sign_ciphertext FROM access_tickets WHERE credential_id = ?")) {
            consulta.setObject(1, credencial.id());
            try (ResultSet fila = consulta.executeQuery()) {
                assertThat(fila.next()).isTrue();
                assertThat(new String(fila.getBytes(1), StandardCharsets.ISO_8859_1)).doesNotContain("TOKEN-SECRETO");
                assertThat(new String(fila.getBytes(2), StandardCharsets.ISO_8859_1)).doesNotContain("SIGN-SECRETO");
            }
        }
    }

    @Test
    void renuevaCuandoElTicketVencio() {
        autoridadEmite("VIEJO", "S", INICIO);
        obtener();

        Instant despues = INICIO.plus(Duration.ofHours(12)).plusSeconds(1);
        relojEn(despues);
        autoridadEmite("NUEVO", "S", despues);

        assertThat(obtener().token()).isEqualTo("NUEVO");
        verify(client, times(2)).loginCms(any(), anyString());
    }

    @Test
    void lasPeticionesConcurrentesProducenUnaSolaLlamadaALaAutoridad() throws Exception {
        CountDownLatch largada = new CountDownLatch(1);
        when(client.loginCms(any(), anyString())).thenAnswer(invocacion -> {
            Thread.sleep(400);
            return respuestaAutoridad("UNICO", "S", INICIO);
        });

        List<Future<TicketAcceso>> resultados = new ArrayList<>();
        try (ExecutorService hilos = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                resultados.add(hilos.submit(() -> {
                    largada.await();
                    return obtener();
                }));
            }
            largada.countDown();
            for (Future<TicketAcceso> resultado : resultados) {
                assertThat(resultado.get().token()).isEqualTo("UNICO");
            }
        }
        verify(client, times(1)).loginCms(any(), anyString());
    }

    @Test
    void trasUnErrorTransitorioEspera60Segundos() {
        when(client.loginCms(any(), anyString())).thenThrow(new AutenticacionAutoridadException(
                Motivo.AUTORIDAD_NO_DISPONIBLE, "wsaa.unavailable", "Fuera de servicio", null));

        assertFalla(Motivo.AUTORIDAD_NO_DISPONIBLE, "wsaa.unavailable");
        relojEn(INICIO.plusSeconds(59));
        assertFalla(Motivo.AUTORIDAD_NO_DISPONIBLE, "wsaa.unavailable");
        verify(client, times(1)).loginCms(any(), anyString());

        relojEn(INICIO.plusSeconds(61));
        reset(client);
        autoridadEmite("RECUPERADO", "S", INICIO.plusSeconds(61));

        assertThat(obtener().token()).isEqualTo("RECUPERADO");
    }

    @Test
    void trasUnErrorPermanenteNoInsisteAunqueLleguenMasPeticiones() {
        when(client.loginCms(any(), anyString())).thenThrow(new AutenticacionAutoridadException(
                Motivo.CREDENCIAL_INVALIDA, "cms.cert.untrusted", "Certificado no confiable", null));

        assertFalla(Motivo.CREDENCIAL_INVALIDA, "cms.cert.untrusted");
        relojEn(INICIO.plus(Duration.ofMinutes(14)));
        assertFalla(Motivo.CREDENCIAL_INVALIDA, "cms.cert.untrusted");

        verify(client, times(1)).loginCms(any(), anyString());
    }

    @Test
    void siAutoridadYaEmitioUnTicketQueNoTenemosInformaElMotivo() {
        when(client.loginCms(any(), anyString())).thenThrow(new AutenticacionAutoridadException(
                Motivo.TICKET_YA_EMITIDO, "coe.alreadyAuthenticated", "Ya posee TA", null));

        assertFalla(Motivo.TICKET_YA_EMITIDO, "coe.alreadyAuthenticated");
    }

    @Test
    void dentroDelMargenUsaElTicketAnteriorSiWsaaFalla() {
        autoridadEmite("ANTERIOR", "S", INICIO);
        obtener();

        relojEn(INICIO.plus(Duration.ofHours(12)).minusSeconds(30));
        when(client.loginCms(any(), anyString())).thenThrow(new AutenticacionAutoridadException(
                Motivo.TICKET_YA_EMITIDO, "coe.alreadyAuthenticated", "Ya posee TA", null));

        assertThat(obtener().token()).isEqualTo("ANTERIOR");
        assertThat(obtener().token()).isEqualTo("ANTERIOR");
        verify(client, times(2)).loginCms(any(), anyString());
    }

    @Test
    void unaCredencialInvalidaNoLlegaALaAutoridadNiGeneraEspera() throws Exception {
        CredencialDescifrada rota = new CredencialDescifrada(credencial.id(), credencial.tenantId(),
                Ambiente.TEST, 20111111112L, "basura".getBytes(StandardCharsets.UTF_8), credencial.clavePrivadaPem(), credencial.dek());

        assertThatThrownBy(() -> manager.obtenerTicket(rota, ServicioAutoridad.WSFE))
                .isInstanceOfSatisfying(AutenticacionAutoridadException.class,
                        e -> assertThat(e.motivo()).isEqualTo(Motivo.CREDENCIAL_INVALIDA));

        verify(client, never()).loginCms(any(), anyString());
        autoridadEmite("OK", "S", INICIO);
        assertThat(obtener().token()).isEqualTo("OK");
    }

    private TicketAcceso obtener() {
        return manager.obtenerTicket(credencial, ServicioAutoridad.WSFE);
    }

    private void relojEn(Instant instante) {
        when(clock.instant()).thenReturn(instante);
    }

    private void autoridadEmite(String token, String sign, Instant generado) {
        when(client.loginCms(any(), anyString())).thenReturn(respuestaAutoridad(token, sign, generado));
    }

    private void assertFalla(Motivo motivo, String codigo) {
        assertThatThrownBy(this::obtener).isInstanceOfSatisfying(AutenticacionAutoridadException.class, e -> {
            assertThat(e.motivo()).isEqualTo(motivo);
            assertThat(e.codigoAutoridad()).isEqualTo(codigo);
        });
    }

    private static String respuestaAutoridad(String token, String sign, Instant generado) {
        return """
                <loginTicketResponse version="1.0">
                  <header>
                    <generationTime>%s</generationTime>
                    <expirationTime>%s</expirationTime>
                  </header>
                  <credentials><token>%s</token><sign>%s</sign></credentials>
                </loginTicketResponse>
                """.formatted(generado, generado.plus(Duration.ofHours(12)), token, sign);
    }
}
