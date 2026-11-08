package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.ConectarAutoridadUseCase.EstadoPaso;
import com.facturacion.application.port.in.ConectarAutoridadUseCase.GenerarSolicitudCommand;
import com.facturacion.application.port.in.ConectarAutoridadUseCase.PasoConexion;
import com.facturacion.application.port.in.ConectarAutoridadUseCase.ResultadoConexion;
import com.facturacion.application.port.in.ConectarAutoridadUseCase.SolicitudCertificado;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.application.port.out.AutenticacionAutoridadPort;
import com.facturacion.application.port.out.ConfiguracionAutoridadRepository;
import com.facturacion.application.port.out.CredencialNoConfiguradaException;
import com.facturacion.application.port.out.CredencialPort;
import com.facturacion.application.port.out.CredencialRepository;
import com.facturacion.application.port.out.FacturacionAutoridadException;
import com.facturacion.application.port.out.FacturacionAutoridadPort;
import com.facturacion.application.port.out.FacturacionAutoridadPort.PuntoVentaAutoridad;
import com.facturacion.application.port.out.GeneradorSolicitudCertificadoPort;
import com.facturacion.application.port.out.GeneradorSolicitudCertificadoPort.SolicitudGenerada;
import com.facturacion.application.port.out.SolicitudCertificadoRepository;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.ServicioAutoridad;
import com.facturacion.domain.certificado.TicketAcceso;
import com.facturacion.domain.factura.MensajeAutoridad;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConectarAutoridadServiceTest {

    private static final SesionPanel SESION = new SesionPanel(UUID.randomUUID(), UUID.randomUUID());
    private static final Instant AHORA = Instant.parse("2026-11-08T12:00:00Z");
    private static final CredencialDescifrada CREDENCIAL = new CredencialDescifrada(
            UUID.randomUUID(), SESION.tenantId(), Ambiente.TEST, 20111111112L, new byte[0], new byte[0], new byte[32]);
    private static final TicketAcceso TICKET = new TicketAcceso("t", "s", AHORA, AHORA.plusSeconds(3600));

    private final GeneradorSolicitudCertificadoPort generador = mock(GeneradorSolicitudCertificadoPort.class);
    private final SolicitudCertificadoRepository solicitudes = mock(SolicitudCertificadoRepository.class);
    private final ConfiguracionAutoridadRepository configuracion = mock(ConfiguracionAutoridadRepository.class);
    private final CredencialPort credenciales = mock(CredencialPort.class);
    private final CredencialRepository resumenes = mock(CredencialRepository.class);
    private final AutenticacionAutoridadPort autenticacion = mock(AutenticacionAutoridadPort.class);
    private final FacturacionAutoridadPort facturacion = mock(FacturacionAutoridadPort.class);
    private final ConectarAutoridadService servicio = new ConectarAutoridadService(generador, solicitudes,
            configuracion, credenciales, resumenes, autenticacion, facturacion, Clock.fixed(AHORA, ZoneOffset.UTC));

    @Test
    void generaElPedidoYGuardaLaClaveConVencimiento() {
        byte[] clave = "clave".getBytes();
        when(generador.generar(20111111112L, "Mi Empresa SA", "fiskit"))
                .thenReturn(new SolicitudGenerada("CSR".getBytes(), clave));

        SolicitudCertificado solicitud = servicio.generarSolicitud(SESION,
                new GenerarSolicitudCommand(Ambiente.LIVE, "20-11111111-2", "  Mi Empresa SA ", "fiskit"));

        assertThat(solicitud.csrPem()).isEqualTo("CSR");
        assertThat(solicitud.nombreArchivo()).isEqualTo("fiskit-20111111112.csr");
        verify(solicitudes).guardar(SESION.tenantId(), Ambiente.LIVE, 20111111112L, "fiskit", clave,
                AHORA.plus(ConectarAutoridadService.VIGENCIA_SOLICITUD));
    }

    @Test
    void rechazaDatosInvalidosAntesDeGenerarClaves() {
        assertCampo(new GenerarSolicitudCommand(Ambiente.TEST, "20111111113", "Empresa", "alias"), "cuit");
        assertCampo(new GenerarSolicitudCommand(Ambiente.TEST, "20111111112", "  ", "alias"), "company_name");
        assertCampo(new GenerarSolicitudCommand(Ambiente.TEST, "20111111112", "Empresa", "con espacio"), "alias");
        assertCampo(new GenerarSolicitudCommand(null, "20111111112", "Empresa", "alias"), "environment");
        verifyNoInteractions(generador, solicitudes);
    }

    @Test
    void sinCertificadoFallaElPrimerPasoYOmiteLosDemas() {
        when(credenciales.obtenerActiva(SESION.tenantId(), Ambiente.TEST))
                .thenThrow(new CredencialNoConfiguradaException(Ambiente.TEST));

        ResultadoConexion resultado = servicio.probarConexion(SESION, Ambiente.TEST);

        assertThat(resultado.exitosa()).isFalse();
        assertThat(resultado.pasos()).extracting(PasoConexion::estado)
                .containsExactly(EstadoPaso.ERROR, EstadoPaso.OMITIDO, EstadoPaso.OMITIDO);
        verifyNoInteractions(autenticacion, facturacion);
    }

    @Test
    void unServicioNoAutorizadoExplicaDondeAutorizarlo() {
        when(credenciales.obtenerActiva(SESION.tenantId(), Ambiente.LIVE)).thenReturn(CREDENCIAL);
        when(autenticacion.obtenerTicket(CREDENCIAL, ServicioAutoridad.WSFE)).thenThrow(new AutenticacionAutoridadException(
                AutenticacionAutoridadException.Motivo.SERVICIO_NO_AUTORIZADO, "coe.notAuthorized", "no", null));

        ResultadoConexion resultado = servicio.probarConexion(SESION, Ambiente.LIVE);

        PasoConexion paso = resultado.pasos().get(1);
        assertThat(paso.estado()).isEqualTo(EstadoPaso.ERROR);
        assertThat(paso.detalle()).contains("Administrador de Relaciones");
        assertThat(paso.codigoAutoridad()).isEqualTo("coe.notAuthorized");
        assertThat(resultado.pasos().get(2).estado()).isEqualTo(EstadoPaso.OMITIDO);
    }

    @Test
    void enHomologacionSinPuntosDeVentaLaConexionEsExitosa() {
        conTicket(Ambiente.TEST);
        when(facturacion.puntosVenta(TICKET, CREDENCIAL)).thenReturn(List.of());

        ResultadoConexion resultado = servicio.probarConexion(SESION, Ambiente.TEST);

        assertThat(resultado.exitosa()).isTrue();
        assertThat(resultado.pasos()).extracting(PasoConexion::estado).containsOnly(EstadoPaso.OK);
    }

    @Test
    void enProduccionHaceFaltaUnPuntoDeVentaHabilitado() {
        conTicket(Ambiente.LIVE);
        PuntoVentaAutoridad bloqueado = new PuntoVentaAutoridad(2, "CAE", true, null);
        when(facturacion.puntosVenta(TICKET, CREDENCIAL)).thenReturn(List.of(bloqueado));

        ResultadoConexion resultado = servicio.probarConexion(SESION, Ambiente.LIVE);

        assertThat(resultado.exitosa()).isFalse();
        assertThat(resultado.pasos().get(2).estado()).isEqualTo(EstadoPaso.ERROR);
        assertThat(resultado.puntosVenta()).containsExactly(bloqueado);

        when(facturacion.puntosVenta(TICKET, CREDENCIAL))
                .thenReturn(List.of(bloqueado, new PuntoVentaAutoridad(3, "CAE", false, null)));
        assertThat(servicio.probarConexion(SESION, Ambiente.LIVE).exitosa()).isTrue();
    }

    @Test
    void unCuitNoRepresentadoSeExplica() {
        conTicket(Ambiente.LIVE);
        when(facturacion.puntosVenta(TICKET, CREDENCIAL)).thenThrow(new FacturacionAutoridadException(
                FacturacionAutoridadException.Motivo.AUTENTICACION_RECHAZADA,
                List.of(new MensajeAutoridad(600, "No aparecio CUIT")), "rechazo", null));

        ResultadoConexion resultado = servicio.probarConexion(SESION, Ambiente.LIVE);

        assertThat(resultado.exitosa()).isFalse();
        assertThat(resultado.pasos().get(2).detalle()).contains("20111111112").contains("delegarle");
        assertThat(resultado.pasos().get(2).codigoAutoridad()).isEqualTo("600");
    }

    @Test
    void validaElPuntoDeVentaPorDefecto() {
        assertThatThrownBy(() -> servicio.guardarPuntoVentaPorDefecto(SESION, Ambiente.TEST, 100_000))
                .isInstanceOfSatisfying(DatosInvalidosException.class,
                        e -> assertThat(e.campo()).isEqualTo("default_point_of_sale"));

        servicio.guardarPuntoVentaPorDefecto(SESION, Ambiente.TEST, 3);
        servicio.guardarPuntoVentaPorDefecto(SESION, Ambiente.LIVE, null);
        verify(configuracion).guardarPuntoVentaPorDefecto(SESION.tenantId(), Ambiente.TEST, 3);
        verify(configuracion).guardarPuntoVentaPorDefecto(SESION.tenantId(), Ambiente.LIVE, null);
    }

    private void conTicket(Ambiente ambiente) {
        when(credenciales.obtenerActiva(SESION.tenantId(), ambiente)).thenReturn(CREDENCIAL);
        when(autenticacion.obtenerTicket(CREDENCIAL, ServicioAutoridad.WSFE)).thenReturn(TICKET);
        when(resumenes.listar(SESION.tenantId())).thenReturn(List.of());
    }

    private void assertCampo(GenerarSolicitudCommand comando, String campo) {
        assertThatThrownBy(() -> servicio.generarSolicitud(SESION, comando))
                .isInstanceOfSatisfying(DatosInvalidosException.class, e -> assertThat(e.campo()).isEqualTo(campo));
        verify(generador, org.mockito.Mockito.never()).generar(anyLong(), anyString(), anyString());
        verify(solicitudes, org.mockito.Mockito.never()).guardar(any(), any(), anyLong(), any(), any(), any());
    }
}
