package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.command.EmitirFacturaCommand;
import com.facturacion.application.port.in.EmitirFacturaUseCase;
import com.facturacion.application.port.in.ResultadoEmision;
import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.application.port.out.AutenticacionAutoridadPort;
import com.facturacion.application.port.out.CredencialPort;
import com.facturacion.application.port.out.FacturaRepository;
import com.facturacion.application.port.out.FacturacionAutoridadException;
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
import com.facturacion.support.FacturasDePrueba;
import com.facturacion.support.PostgresIntegrationTest;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Caso de uso completo contra PostgreSQL con RLS; solo la autoridad fiscal y las credenciales son dobles. */
@SpringBootTest
class EmitirFacturaIT extends PostgresIntegrationTest {

    private static final TicketAcceso TICKET =
            new TicketAcceso("T", "S", Instant.now(), Instant.now().plus(Duration.ofHours(12)));
    private static final LocalDate VENCIMIENTO = LocalDate.of(2026, 11, 17);

    @Autowired
    private EmitirFacturaUseCase emitirFactura;

    @Autowired
    private FacturaRepository facturas;

    @Autowired
    private com.facturacion.application.port.in.ReconciliarFacturasUseCase reconciliarFacturas;

    @MockitoBean
    private CredencialPort credenciales;

    @MockitoBean
    private AutenticacionAutoridadPort autenticacion;

    @MockitoBean
    private FacturacionAutoridadPort wsfe;

    private ContextoTenant contexto;

    @BeforeEach
    void preparar() throws SQLException {
        contexto = new ContextoTenant(UUID.randomUUID(), Ambiente.TEST);
        UUID credencialId = UUID.randomUUID();
        try (Connection conexion = conexionAdmin(); Statement sentencia = conexion.createStatement()) {
            sentencia.execute("INSERT INTO tenants (id, legal_name, contact_email) VALUES ('%s', 'T', 't@t')"
                    .formatted(contexto.tenantId()));
            sentencia.execute("""
                    INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                        certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id, certificate_sha256,
                        valid_from, valid_until)
                    VALUES ('%s', '%s', 'TEST', '\\x00', '\\x01', '\\x00', '\\x00', '\\x00', 'k', '\\x00',
                        now(), now() + interval '1 year')
                    """.formatted(credencialId, contexto.tenantId()));
        }
        when(credenciales.obtenerActiva(any(), any())).thenReturn(new CredencialDescifrada(
                credencialId, contexto.tenantId(), Ambiente.TEST, 20999999995L, new byte[0], new byte[0], new byte[32]));
        when(autenticacion.obtenerTicket(any(), any())).thenReturn(TICKET);
        when(wsfe.ultimoAutorizado(any(), any(), anyInt(), any())).thenReturn(0L);
    }

    @Test
    void persisteLaFacturaAutorizadaYSuHistorial() throws SQLException {
        when(wsfe.solicitarCae(any(), any(), any(), anyLong())).thenReturn(new RespuestaCae(true, "76451234567890",
                VENCIMIENTO, List.of(new MensajeAutoridad(10217, "Observación")), List.of()));

        ResultadoEmision resultado = emitir("clave-1", FacturasDePrueba.facturaA());

        assertThat(resultado.estado()).isEqualTo(EstadoFactura.AUTHORIZED);
        assertThat(resultado.numero()).isEqualTo(1);
        assertThat(resultado.observaciones()).containsExactly(new MensajeAutoridad(10217, "Observación"));
        assertThat(columnas(resultado.facturaId(),
                "status, voucher_number, cae, cae_due_date, authority_result, total_amount, receiver_vat_condition_id"))
                .containsExactly("AUTHORIZED", "1", "76451234567890", "2026-11-17", "A", "121.00", "1");
        assertThat(historial(resultado.facturaId())).containsExactly(
                "CREATED null>PENDING", "STATUS_CHANGED PENDING>PROCESSING", "STATUS_CHANGED PROCESSING>AUTHORIZED");
    }

    @Test
    void laIdempotenciaDevuelveLaMismaFacturaYDetectaConflictos() {
        when(wsfe.solicitarCae(any(), any(), any(), anyLong()))
                .thenReturn(new RespuestaCae(true, "76451234567890", VENCIMIENTO, List.of(), List.of()));

        ResultadoEmision primero = emitir("clave-1", FacturasDePrueba.facturaA());
        ResultadoEmision segundo = emitir("clave-1", FacturasDePrueba.facturaA());

        assertThat(segundo).isEqualTo(primero);
        verify(wsfe, times(1)).solicitarCae(any(), any(), any(), anyLong());
        assertThatThrownBy(() -> emitir("clave-1", FacturasDePrueba.facturaA(new BigDecimal("200.00"))))
                .isInstanceOf(IdempotenciaConflictoException.class);
    }

    @Test
    void unRechazoLiberaElNumeroParaLaSiguienteFactura() throws SQLException {
        List<MensajeAutoridad> errores = List.of(new MensajeAutoridad(10013, "Documento inválido"));
        when(wsfe.solicitarCae(any(), any(), any(), anyLong()))
                .thenReturn(new RespuestaCae(false, null, null, List.of(), errores))
                .thenReturn(new RespuestaCae(true, "76451234567890", VENCIMIENTO, List.of(), List.of()));

        ResultadoEmision rechazada = emitir("clave-1", FacturasDePrueba.facturaA());
        ResultadoEmision aprobada = emitir("clave-2", FacturasDePrueba.facturaA());

        assertThat(rechazada.estado()).isEqualTo(EstadoFactura.REJECTED);
        assertThat(rechazada.errores()).isEqualTo(errores);
        assertThat(columnas(rechazada.facturaId(), "voucher_number, authority_result")).containsExactly(null, "R");
        assertThat(aprobada.numero()).isEqualTo(1);
    }

    @Test
    void unaRespuestaPerdidaSeReconciliaAlReintentar() throws SQLException {
        when(wsfe.solicitarCae(any(), any(), any(), anyLong()))
                .thenThrow(new FacturacionAutoridadException(FacturacionAutoridadException.Motivo.RESULTADO_INCIERTO, "timeout"));
        ResultadoEmision incierta = emitir("clave-1", FacturasDePrueba.facturaA());
        assertThat(incierta.estado()).isEqualTo(EstadoFactura.RECONCILING);
        assertThat(columnas(incierta.facturaId(), "voucher_number")).containsExactly("1");

        when(wsfe.consultar(any(), any(), anyInt(), any(), anyLong())).thenReturn(Optional.of(
                new ComprobanteRegistrado(1, 80, FacturasDePrueba.CUIT_RECEPTOR, FacturasDePrueba.FECHA,
                        new BigDecimal("121.0"), "76451234567890", VENCIMIENTO)));
        ResultadoEmision resuelta = emitir("clave-1", FacturasDePrueba.facturaA());

        assertThat(resuelta.estado()).isEqualTo(EstadoFactura.AUTHORIZED);
        assertThat(resuelta.cae()).isEqualTo("76451234567890");
        assertThat(historial(resuelta.facturaId())).endsWith("STATUS_CHANGED RECONCILING>AUTHORIZED");
    }

    @Test
    void unFalloDeWsaaQuedaRegistradoYLaFacturaPendiente() throws SQLException {
        when(autenticacion.obtenerTicket(any(), any())).thenThrow(new AutenticacionAutoridadException(
                AutenticacionAutoridadException.Motivo.AUTORIDAD_NO_DISPONIBLE, "wsaa.unavailable", "Fuera de servicio", null));

        assertThatThrownBy(() -> emitir("clave-1", FacturasDePrueba.facturaA()))
                .isInstanceOf(AutenticacionAutoridadException.class);

        try (Connection conexion = conexionAdmin(); Statement sentencia = conexion.createStatement();
                ResultSet fila = sentencia.executeQuery("""
                        SELECT i.status, l.event_type, l.authority_operation, l.error_code
                        FROM invoices i JOIN invoice_logs l ON l.invoice_id = i.id
                        WHERE i.tenant_id = '%s' ORDER BY l.id DESC LIMIT 1
                        """.formatted(contexto.tenantId()))) {
            assertThat(fila.next()).isTrue();
            assertThat(List.of(fila.getString(1), fila.getString(2), fila.getString(3), fila.getString(4)))
                    .containsExactly("PENDING", "AUTHORITY_ERROR", "loginCms", "wsaa.unavailable");
        }
    }

    @Test
    void otroTenantNoVeLaFactura() {
        when(wsfe.solicitarCae(any(), any(), any(), anyLong()))
                .thenReturn(new RespuestaCae(true, "76451234567890", VENCIMIENTO, List.of(), List.of()));
        ResultadoEmision resultado = emitir("clave-1", FacturasDePrueba.facturaA());

        assertThatThrownBy(() -> facturas.obtener(UUID.randomUUID(), resultado.facturaId()))
                .isInstanceOf(EmptyResultDataAccessException.class);
    }

    @Test
    void lasEmisionesConcurrentesDelMismoPuntoDeVentaSeNumeranSinColisiones() throws Exception {
        AtomicLong ultimo = new AtomicLong();
        when(wsfe.ultimoAutorizado(any(), any(), anyInt(), any())).thenAnswer(i -> ultimo.get());
        when(wsfe.solicitarCae(any(), any(), any(), anyLong())).thenAnswer(invocacion -> {
            long numero = invocacion.getArgument(3);
            Thread.sleep(50);
            // Como la autoridad fiscal: solo acepta el número siguiente al último autorizado
            if (!ultimo.compareAndSet(numero - 1, numero)) {
                return new RespuestaCae(false, null, null, List.of(), List.of(new MensajeAutoridad(10016, "No correlativo")));
            }
            return new RespuestaCae(true, "7645123456789" + (numero % 10), VENCIMIENTO, List.of(), List.of());
        });

        CountDownLatch largada = new CountDownLatch(1);
        List<Future<ResultadoEmision>> futuros = new ArrayList<>();
        try (ExecutorService hilos = Executors.newFixedThreadPool(4)) {
            for (int i = 0; i < 4; i++) {
                DatosFactura datos = FacturasDePrueba.facturaA(new BigDecimal(100 + i + ".00"));
                String clave = "concurrente-" + i;
                futuros.add(hilos.submit(() -> {
                    largada.await();
                    return emitir(clave, datos);
                }));
            }
            largada.countDown();
            List<Long> numeros = new ArrayList<>();
            for (Future<ResultadoEmision> futuro : futuros) {
                ResultadoEmision resultado = futuro.get();
                assertThat(resultado.estado()).isEqualTo(EstadoFactura.AUTHORIZED);
                numeros.add(resultado.numero());
            }
            assertThat(numeros).containsExactlyInAnyOrder(1L, 2L, 3L, 4L);
        }
    }

    @Test
    void elReconciliadorResuelveLaFacturaSinQueElClienteReintente() throws SQLException {
        when(wsfe.solicitarCae(any(), any(), any(), anyLong()))
                .thenThrow(new FacturacionAutoridadException(FacturacionAutoridadException.Motivo.RESULTADO_INCIERTO, "timeout"));
        ResultadoEmision incierta = emitir("clave-1", FacturasDePrueba.facturaA());
        when(wsfe.consultar(any(), any(), anyInt(), any(), anyLong())).thenReturn(Optional.of(
                new ComprobanteRegistrado(1, 80, FacturasDePrueba.CUIT_RECEPTOR, FacturasDePrueba.FECHA,
                        new BigDecimal("121.0"), "76451234567890", VENCIMIENTO)));

        // Recién creada no se toca: podría haber una emisión en curso
        assertThat(reconciliarFacturas.reconciliarPendientes().autorizadas()).isZero();

        // Simula que pasaron 10 minutos. Sin desactivar triggers, set_updated_at pisaría el valor con now().
        try (Connection conexion = conexionAdmin(); Statement sentencia = conexion.createStatement()) {
            sentencia.execute("SET session_replication_role = replica");
            sentencia.execute("UPDATE invoices SET updated_at = now() - interval '10 minutes' WHERE id = '%s'"
                    .formatted(incierta.facturaId()));
        }
        assertThat(reconciliarFacturas.reconciliarPendientes().autorizadas()).isEqualTo(1);

        assertThat(columnas(incierta.facturaId(), "status, cae, voucher_number"))
                .containsExactly("AUTHORIZED", "76451234567890", "1");
    }

    private ResultadoEmision emitir(String clave, DatosFactura datos) {
        return emitirFactura.emitir(contexto, new EmitirFacturaCommand(clave, datos));
    }

    private static List<String> columnas(UUID facturaId, String columnas) throws SQLException {
        try (Connection conexion = conexionAdmin();
                PreparedStatement consulta = conexion.prepareStatement(
                        "SELECT " + columnas + " FROM invoices WHERE id = ?")) {
            consulta.setObject(1, facturaId);
            try (ResultSet fila = consulta.executeQuery()) {
                assertThat(fila.next()).isTrue();
                List<String> valores = new ArrayList<>();
                for (int i = 1; i <= fila.getMetaData().getColumnCount(); i++) {
                    valores.add(fila.getString(i));
                }
                return valores;
            }
        }
    }

    private static List<String> historial(UUID facturaId) throws SQLException {
        try (Connection conexion = conexionAdmin();
                PreparedStatement consulta = conexion.prepareStatement("""
                        SELECT event_type || ' ' || coalesce(previous_status, 'null') || '>' || coalesce(new_status, 'null')
                        FROM invoice_logs WHERE invoice_id = ? ORDER BY id
                        """)) {
            consulta.setObject(1, facturaId);
            try (ResultSet filas = consulta.executeQuery()) {
                List<String> eventos = new ArrayList<>();
                while (filas.next()) {
                    eventos.add(filas.getString(1));
                }
                return eventos;
            }
        }
    }
}
