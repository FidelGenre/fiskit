package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.port.in.ReconciliarFacturasUseCase.Resumen;
import com.facturacion.application.port.out.AutenticacionAutoridadPort;
import com.facturacion.application.port.out.BloqueoNumeracionPort;
import com.facturacion.application.port.out.CredencialPort;
import com.facturacion.application.port.out.FacturacionAutoridadException;
import com.facturacion.application.port.out.FacturacionAutoridadPort;
import com.facturacion.application.port.out.FacturacionAutoridadPort.ComprobanteRegistrado;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.TicketAcceso;
import com.facturacion.domain.factura.EstadoFactura;
import com.facturacion.domain.factura.Factura;
import com.facturacion.support.FacturasDePrueba;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReconciliarFacturasServiceTest {

    private static final ContextoTenant CONTEXTO = new ContextoTenant(UUID.randomUUID(), Ambiente.TEST);
    private static final CredencialDescifrada CREDENCIAL = new CredencialDescifrada(
            UUID.randomUUID(), CONTEXTO.tenantId(), Ambiente.TEST, 20999999995L, new byte[0], new byte[0], new byte[32]);
    private static final LocalDate VENCIMIENTO = LocalDate.of(2026, 11, 17);

    private final FacturacionAutoridadPort wsfe = mock(FacturacionAutoridadPort.class);
    private final AutenticacionAutoridadPort autenticacion = mock(AutenticacionAutoridadPort.class);
    private final FacturaRepositoryEnMemoria facturas = new FacturaRepositoryEnMemoria();
    private ReconciliarFacturasService servicio;
    private Factura pendiente;

    @BeforeEach
    void preparar() {
        CredencialPort credenciales = (tenantId, ambiente) -> CREDENCIAL;
        BloqueoNumeracionPort bloqueo = new BloqueoNumeracionPort() {
            @Override
            public <T> T ejecutarConBloqueo(UUID tenantId, String clave, Supplier<T> accion) {
                return accion.get();
            }
        };
        when(autenticacion.obtenerTicket(any(), any()))
                .thenReturn(new TicketAcceso("T", "S", Instant.now(), Instant.now().plus(Duration.ofHours(12))));
        servicio = new ReconciliarFacturasService(credenciales, autenticacion, wsfe, facturas, bloqueo,
                Clock.systemUTC(), Duration.ofMinutes(2), 50);

        // Una factura enviada cuya respuesta se perdió: queda en RECONCILING con el número 42
        Factura registrada = facturas.registrar(CONTEXTO, CREDENCIAL.id(), "clave-1", FacturasDePrueba.facturaA());
        facturas.asignarNumero(CONTEXTO.tenantId(), registrada.id(), 42);
        pendiente = facturas.marcarParaReconciliar(CONTEXTO.tenantId(), registrada.id(), "timeout");
    }

    @Test
    void autorizaLaFacturaSiLaAutoridadLaTieneRegistrada() {
        when(wsfe.consultar(any(), any(), anyInt(), any(), anyLong())).thenReturn(Optional.of(
                new ComprobanteRegistrado(42, 80, FacturasDePrueba.CUIT_RECEPTOR, FacturasDePrueba.FECHA,
                        new BigDecimal("121.00"), "76451234567890", VENCIMIENTO)));

        Resumen resumen = servicio.reconciliarPendientes();

        assertThat(resumen).isEqualTo(new Resumen(1, 0, 0));
        Factura factura = facturas.obtener(CONTEXTO.tenantId(), pendiente.id());
        assertThat(factura.estado()).isEqualTo(EstadoFactura.AUTHORIZED);
        assertThat(factura.cae()).isEqualTo("76451234567890");
    }

    @Test
    void liberaElNumeroSiLaAutoridadNoLaRegistro() {
        when(wsfe.consultar(any(), any(), anyInt(), any(), anyLong())).thenReturn(Optional.empty());

        assertThat(servicio.reconciliarPendientes()).isEqualTo(new Resumen(0, 1, 0));
        Factura factura = facturas.obtener(CONTEXTO.tenantId(), pendiente.id());
        assertThat(factura.estado()).isEqualTo(EstadoFactura.PENDING);
        assertThat(factura.numero()).isNull();
    }

    @Test
    void siLaAutoridadNoRespondeLaFacturaQuedaParaLaProximaPasada() {
        when(wsfe.consultar(any(), any(), anyInt(), any(), anyLong())).thenThrow(
                new FacturacionAutoridadException(FacturacionAutoridadException.Motivo.AUTORIDAD_NO_DISPONIBLE, "caída"));

        assertThat(servicio.reconciliarPendientes()).isEqualTo(new Resumen(0, 0, 1));
        assertThat(facturas.obtener(CONTEXTO.tenantId(), pendiente.id()).estado()).isEqualTo(EstadoFactura.RECONCILING);
    }

    @Test
    void noTocaFacturasQueYaTerminaron() {
        facturas.registrarAutorizacion(CONTEXTO.tenantId(), pendiente.id(), 42, "76451234567890", VENCIMIENTO,
                java.util.List.of());

        assertThat(servicio.reconciliarPendientes()).isEqualTo(new Resumen(0, 0, 0));
        verify(wsfe, never()).consultar(any(), any(), anyInt(), any(), anyLong());
    }

    @Test
    void siElClienteReintentaDespuesDeReconciliarRecibeLaFacturaAutorizada() {
        when(wsfe.consultar(any(), any(), anyInt(), any(), anyLong())).thenReturn(Optional.of(
                new ComprobanteRegistrado(42, 80, FacturasDePrueba.CUIT_RECEPTOR, FacturasDePrueba.FECHA,
                        new BigDecimal("121.00"), "76451234567890", VENCIMIENTO)));
        servicio.reconciliarPendientes();

        Factura repetida = facturas.registrar(CONTEXTO, CREDENCIAL.id(), "clave-1", FacturasDePrueba.facturaA());

        assertThat(repetida.estado()).isEqualTo(EstadoFactura.AUTHORIZED);
        assertThat(repetida.numero()).isEqualTo(42);
    }
}
