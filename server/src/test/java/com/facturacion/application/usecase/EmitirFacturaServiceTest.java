package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.command.EmitirFacturaCommand;
import com.facturacion.application.port.in.ResultadoEmision;
import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.application.port.out.AutenticacionAutoridadPort;
import com.facturacion.application.port.out.BloqueoNumeracionPort;
import com.facturacion.application.port.out.CredencialPort;
import com.facturacion.application.port.out.FacturacionAutoridadException;
import com.facturacion.application.port.out.FacturacionAutoridadException.Motivo;
import com.facturacion.application.port.out.FacturacionAutoridadPort;
import com.facturacion.application.port.out.FacturacionAutoridadPort.ComprobanteRegistrado;
import com.facturacion.application.port.out.FacturacionAutoridadPort.RespuestaCae;
import com.facturacion.application.port.out.IdempotenciaConflictoException;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.TicketAcceso;
import com.facturacion.domain.factura.DatosFactura;
import com.facturacion.domain.factura.EstadoFactura;
import com.facturacion.domain.factura.MensajeAutoridad;
import com.facturacion.domain.factura.TipoComprobante;
import com.facturacion.support.FacturasDePrueba;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EmitirFacturaServiceTest {

    private static final ContextoTenant CONTEXTO = new ContextoTenant(UUID.randomUUID(), Ambiente.TEST);
    private static final CredencialDescifrada CREDENCIAL = new CredencialDescifrada(
            UUID.randomUUID(), CONTEXTO.tenantId(), Ambiente.TEST, 20999999995L, new byte[0], new byte[0], new byte[32]);
    private static final TicketAcceso TICKET =
            new TicketAcceso("T", "S", Instant.now(), Instant.now().plus(Duration.ofHours(12)));
    private static final DatosFactura DATOS = FacturasDePrueba.facturaA();
    private static final LocalDate VENCIMIENTO = LocalDate.of(2026, 11, 17);

    private final AutenticacionAutoridadPort autenticacion = mock(AutenticacionAutoridadPort.class);
    private final FacturacionAutoridadPort wsfe = mock(FacturacionAutoridadPort.class);
    private final FacturaRepositoryEnMemoria facturas = new FacturaRepositoryEnMemoria();
    private final List<String> clavesBloqueadas = new ArrayList<>();
    private EmitirFacturaService servicio;

    @BeforeEach
    void preparar() {
        CredencialPort credenciales = (tenantId, ambiente) -> CREDENCIAL;
        BloqueoNumeracionPort bloqueo = new BloqueoNumeracionPort() {
            @Override
            public <T> T ejecutarConBloqueo(UUID tenantId, String clave, Supplier<T> accion) {
                clavesBloqueadas.add(clave);
                return accion.get();
            }
        };
        servicio = new EmitirFacturaService(credenciales, autenticacion, wsfe, facturas, bloqueo);
        when(autenticacion.obtenerTicket(any(), any())).thenReturn(TICKET);
        when(wsfe.ultimoAutorizado(any(), any(), anyInt(), any())).thenReturn(41L);
    }

    @Test
    void emiteConElNumeroSiguienteAlUltimoAutorizado() {
        autoridadAprueba();

        ResultadoEmision resultado = emitir("clave-1");

        assertThat(resultado.estado()).isEqualTo(EstadoFactura.AUTHORIZED);
        assertThat(resultado.numero()).isEqualTo(42);
        assertThat(resultado.cae()).isEqualTo("76451234567890");
        assertThat(resultado.caeVencimiento()).isEqualTo(VENCIMIENTO);
        assertThat(clavesBloqueadas).containsExactly("wsfe:TEST:20999999995:1:1");
        assertThat(facturas.historial).containsExactly("CREATED", "PENDING->PROCESSING", "PROCESSING->AUTHORIZED");
    }

    @Test
    void unRechazoDeAutoridadEsUnResultadoYLiberaElNumero() {
        List<MensajeAutoridad> errores = List.of(new MensajeAutoridad(10013, "Documento del receptor inválido"));
        when(wsfe.solicitarCae(any(), any(), any(), anyLong()))
                .thenReturn(new RespuestaCae(false, null, null, List.of(), errores));

        ResultadoEmision resultado = emitir("clave-1");

        assertThat(resultado.estado()).isEqualTo(EstadoFactura.REJECTED);
        assertThat(resultado.numero()).isNull();
        assertThat(resultado.errores()).isEqualTo(errores);
        assertThat(facturas.facturas.get(resultado.facturaId()).numero()).isNull();
    }

    @Test
    void repetirConLaMismaClaveDevuelveElResultadoSinVolverALaAutoridad() {
        autoridadAprueba();
        ResultadoEmision primero = emitir("clave-1");

        ResultadoEmision segundo = emitir("clave-1");

        assertThat(segundo).isEqualTo(primero);
        verify(wsfe).solicitarCae(any(), any(), any(), anyLong());
    }

    @Test
    void laMismaClaveConOtrosDatosEsUnConflicto() {
        autoridadAprueba();
        emitir("clave-1");

        assertThatThrownBy(() -> servicio.emitir(CONTEXTO,
                new EmitirFacturaCommand("clave-1", FacturasDePrueba.facturaA(new BigDecimal("200.00")))))
                .isInstanceOf(IdempotenciaConflictoException.class);
    }

    @Test
    void siSePierdeLaRespuestaQuedaParaReconciliarConSuNumero() {
        when(wsfe.solicitarCae(any(), any(), any(), anyLong()))
                .thenThrow(new FacturacionAutoridadException(Motivo.RESULTADO_INCIERTO, "timeout"));

        ResultadoEmision resultado = emitir("clave-1");

        assertThat(resultado.estado()).isEqualTo(EstadoFactura.RECONCILING);
        assertThat(facturas.facturas.get(resultado.facturaId()).numero()).isEqualTo(42);
    }

    @Test
    void alReintentarUnaFacturaQueAutoridadSiAutorizoLaRecuperaSinEmitirOtra() {
        when(wsfe.solicitarCae(any(), any(), any(), anyLong()))
                .thenThrow(new FacturacionAutoridadException(Motivo.RESULTADO_INCIERTO, "timeout"));
        emitir("clave-1");
        when(wsfe.consultar(any(), any(), eq(1), eq(TipoComprobante.FACTURA_A), eq(42L)))
                .thenReturn(Optional.of(new ComprobanteRegistrado(42, 80, FacturasDePrueba.CUIT_RECEPTOR,
                        FacturasDePrueba.FECHA, new BigDecimal("121.0"), "76451234567890", VENCIMIENTO)));

        ResultadoEmision resultado = emitir("clave-1");

        assertThat(resultado.estado()).isEqualTo(EstadoFactura.AUTHORIZED);
        assertThat(resultado.numero()).isEqualTo(42);
        assertThat(resultado.cae()).isEqualTo("76451234567890");
        verify(wsfe).solicitarCae(any(), any(), any(), anyLong());
    }

    @Test
    void alReintentarUnaFacturaQueAutoridadNoRegistroLaVuelveAEmitir() {
        when(wsfe.solicitarCae(any(), any(), any(), anyLong()))
                .thenThrow(new FacturacionAutoridadException(Motivo.RESULTADO_INCIERTO, "timeout"))
                .thenReturn(aprobada());
        emitir("clave-1");
        when(wsfe.consultar(any(), any(), anyInt(), any(), anyLong())).thenReturn(Optional.empty());

        ResultadoEmision resultado = emitir("clave-1");

        assertThat(resultado.estado()).isEqualTo(EstadoFactura.AUTHORIZED);
        assertThat(facturas.historial).contains("RECONCILING->PENDING");
    }

    @Test
    void siElNumeroLoUsoOtroComprobanteNoSeAtribuyeEseCae() {
        when(wsfe.solicitarCae(any(), any(), any(), anyLong()))
                .thenThrow(new FacturacionAutoridadException(Motivo.RESULTADO_INCIERTO, "timeout"))
                .thenReturn(aprobada());
        emitir("clave-1");
        when(wsfe.consultar(any(), any(), anyInt(), any(), anyLong()))
                .thenReturn(Optional.of(new ComprobanteRegistrado(42, 80, 20111111112L,
                        FacturasDePrueba.FECHA, new BigDecimal("999.00"), "11111111111111", VENCIMIENTO)));
        when(wsfe.ultimoAutorizado(any(), any(), anyInt(), any())).thenReturn(42L);

        ResultadoEmision resultado = emitir("clave-1");

        assertThat(resultado.numero()).isEqualTo(43);
        assertThat(resultado.cae()).isEqualTo("76451234567890");
    }

    @Test
    void siWsaaFallaNoSeEnviaNadaYLaFacturaQuedaPendiente() {
        when(autenticacion.obtenerTicket(any(), any())).thenThrow(new AutenticacionAutoridadException(
                AutenticacionAutoridadException.Motivo.CREDENCIAL_INVALIDA, "cms.cert.expired", "vencido", null));

        assertThatThrownBy(() -> emitir("clave-1")).isInstanceOf(AutenticacionAutoridadException.class);

        verifyNoInteractions(wsfe);
        assertThat(facturas.facturas.values()).singleElement()
                .satisfies(f -> assertThat(f.estado()).isEqualTo(EstadoFactura.PENDING));
        assertThat(facturas.historial).containsExactly("CREATED", "AUTHORITY_ERROR loginCms");
    }

    @Test
    void unErrorInternoDeAutoridadAlPedirCaeLiberaElNumeroYPermiteReintentar() {
        when(wsfe.solicitarCae(any(), any(), any(), anyLong()))
                .thenThrow(new FacturacionAutoridadException(Motivo.AUTORIDAD_NO_DISPONIBLE,
                        List.of(new MensajeAutoridad(501, "Error interno")), "interno", null))
                .thenReturn(aprobada());

        assertThatThrownBy(() -> emitir("clave-1"))
                .isInstanceOfSatisfying(FacturacionAutoridadException.class, e -> assertThat(e.reintentable()).isTrue());
        assertThat(facturas.historial).endsWith("PROCESSING->PENDING");

        assertThat(emitir("clave-1").estado()).isEqualTo(EstadoFactura.AUTHORIZED);
        verify(wsfe, never()).consultar(any(), any(), anyInt(), any(), anyLong());
    }

    private ResultadoEmision emitir(String clave) {
        return servicio.emitir(CONTEXTO, new EmitirFacturaCommand(clave, DATOS));
    }

    private void autoridadAprueba() {
        when(wsfe.solicitarCae(any(), any(), any(), anyLong())).thenReturn(aprobada());
    }

    private static RespuestaCae aprobada() {
        return new RespuestaCae(true, "76451234567890", VENCIMIENTO, List.of(), List.of());
    }
}
