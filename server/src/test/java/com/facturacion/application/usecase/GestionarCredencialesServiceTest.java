package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.in.GestionarCredencialesUseCase.CredencialResumen;
import com.facturacion.application.port.in.GestionarCredencialesUseCase.RegistrarCredencialCommand;
import com.facturacion.application.port.out.CredencialRepository;
import com.facturacion.application.port.out.SolicitudCertificadoRepository;
import com.facturacion.application.port.out.ValidadorCertificadoPort;
import com.facturacion.application.port.out.ValidadorCertificadoPort.CertificadoInfo;
import com.facturacion.domain.certificado.Ambiente;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GestionarCredencialesServiceTest {

    private static final SesionPanel SESION = new SesionPanel(UUID.randomUUID(), UUID.randomUUID());
    private static final byte[] PEM = "pem".getBytes();

    private final ValidadorCertificadoPort validador = mock(ValidadorCertificadoPort.class);
    private final CredencialRepository repositorio = mock(CredencialRepository.class);
    private final SolicitudCertificadoRepository solicitudes = mock(SolicitudCertificadoRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-08T12:00:00Z"), ZoneOffset.UTC);
    private final GestionarCredencialesService servicio =
            new GestionarCredencialesService(validador, repositorio, solicitudes, clock);

    @Test
    void registraCuandoElCuitCoincideConElDelCertificado() {
        CertificadoInfo info = info(20111111112L);
        when(validador.validar(PEM, PEM)).thenReturn(info);
        CredencialResumen resumen = new CredencialResumen(UUID.randomUUID(), Ambiente.TEST, 20111111112L,
                Instant.EPOCH, Instant.EPOCH, "ACTIVE", Instant.EPOCH);
        when(repositorio.registrar(SESION.tenantId(), Ambiente.TEST, 20111111112L, PEM, PEM, info)).thenReturn(resumen);

        assertThat(servicio.registrar(SESION, comando("20-11111111-2"))).isEqualTo(resumen);
    }

    @Test
    void rechazaUnCuitConDigitoVerificadorInvalidoSinLeerArchivos() {
        assertCampo(() -> servicio.registrar(SESION, comando("20111111113")), "cuit");
        verifyNoInteractions(validador, repositorio);
    }

    @Test
    void rechazaUnCertificadoDeOtroCuit() {
        when(validador.validar(PEM, PEM)).thenReturn(info(33693450239L));

        assertCampo(() -> servicio.registrar(SESION, comando("20111111112")), "cuit");
        verify(repositorio, org.mockito.Mockito.never()).registrar(any(), any(), anyLong(), any(), any(), any());
    }

    @Test
    void rechazaUnCertificadoSinCuit() {
        when(validador.validar(PEM, PEM)).thenReturn(info(null));

        assertCampo(() -> servicio.registrar(SESION, comando("20111111112")), "certificate");
    }

    @Test
    void rechazaArchivosVaciosOGrandes() {
        assertCampo(() -> servicio.registrar(SESION,
                new RegistrarCredencialCommand(Ambiente.TEST, "20111111112", new byte[0], PEM)), "certificate");
        assertCampo(() -> servicio.registrar(SESION,
                new RegistrarCredencialCommand(Ambiente.TEST, "20111111112", PEM, new byte[70_000])), "private_key");
        verify(validador, org.mockito.Mockito.never()).validar(any(), eq(PEM));
    }

    @Test
    void sinClaveUsaLaDelPedidoGeneradoYLoBorra() {
        byte[] generada = "generada".getBytes();
        when(solicitudes.clavePendiente(SESION.tenantId(), Ambiente.TEST, 20111111112L, clock.instant()))
                .thenReturn(Optional.of(generada));
        CertificadoInfo info = info(20111111112L);
        when(validador.validar(PEM, generada)).thenReturn(info);

        servicio.registrar(SESION, new RegistrarCredencialCommand(Ambiente.TEST, "20111111112", PEM, null));

        verify(repositorio).registrar(SESION.tenantId(), Ambiente.TEST, 20111111112L, PEM, generada, info);
        verify(solicitudes).borrar(SESION.tenantId(), Ambiente.TEST, 20111111112L);
    }

    @Test
    void sinClaveNiPedidoGeneradoPideLaClave() {
        when(solicitudes.clavePendiente(any(), any(), anyLong(), any())).thenReturn(Optional.empty());

        assertCampo(() -> servicio.registrar(SESION,
                new RegistrarCredencialCommand(Ambiente.TEST, "20111111112", PEM, new byte[0])), "private_key");
        verifyNoInteractions(validador);
    }

    @Test
    void unCertificadoDeOtroPedidoSeInformaEnElCertificado() {
        byte[] generada = "generada".getBytes();
        when(solicitudes.clavePendiente(any(), any(), anyLong(), any())).thenReturn(Optional.of(generada));
        when(validador.validar(PEM, generada))
                .thenThrow(new DatosInvalidosException("private_key", "La clave privada no corresponde al certificado"));

        assertCampo(() -> servicio.registrar(SESION,
                new RegistrarCredencialCommand(Ambiente.TEST, "20111111112", PEM, null)), "certificate");
        verify(solicitudes, org.mockito.Mockito.never()).borrar(any(), any(), anyLong());
    }

    private static RegistrarCredencialCommand comando(String cuit) {
        return new RegistrarCredencialCommand(Ambiente.TEST, cuit, PEM, PEM);
    }

    private static CertificadoInfo info(Long cuit) {
        return new CertificadoInfo(cuit, Instant.EPOCH, Instant.EPOCH.plusSeconds(1), new byte[32]);
    }

    private static void assertCampo(org.assertj.core.api.ThrowableAssert.ThrowingCallable llamada, String campo) {
        assertThatThrownBy(llamada).isInstanceOfSatisfying(DatosInvalidosException.class,
                e -> assertThat(e.campo()).isEqualTo(campo));
    }
}
