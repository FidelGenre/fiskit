package com.facturacion.presentation.rest.v1.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.command.EmitirFacturaCommand;
import com.facturacion.application.port.in.AutenticarApiKeyUseCase;
import com.facturacion.application.port.in.ConsultarFacturaUseCase;
import com.facturacion.application.port.in.EmitirFacturaUseCase;
import com.facturacion.application.port.in.FacturaNoEncontradaException;
import com.facturacion.application.port.in.ResultadoEmision;
import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.application.port.out.FacturacionAutoridadException;
import com.facturacion.application.port.out.IdempotenciaConflictoException;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.factura.EstadoFactura;
import com.facturacion.domain.factura.MensajeAutoridad;
import com.facturacion.domain.factura.TipoComprobante;
import com.facturacion.infrastructure.config.ClockConfiguration;
import com.facturacion.presentation.rest.error.ApiErrors;
import com.facturacion.presentation.rest.v1.mapper.InvoiceApiMapper;
import com.facturacion.presentation.security.SecurityConfiguration;
import com.facturacion.support.FacturasDePrueba;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(InvoiceController.class)
@Import({SecurityConfiguration.class, InvoiceApiMapper.class, ApiErrors.class, ClockConfiguration.class})
class InvoiceControllerTest {

    private static final String CLAVE = "sk_test_" + "a".repeat(32);
    private static final ContextoTenant CONTEXTO = new ContextoTenant(UUID.randomUUID(), Ambiente.TEST);
    private static final UUID ID = UUID.fromString("0b4bd6b1-5a1e-4c55-9d0e-7f6c7b1a2c3d");
    private static final String FACTURA_A = """
            {
              "point_of_sale": 1,
              "voucher_type": "invoice_a",
              "concept": "products",
              "date": "2026-11-07",
              "receiver": {"document_type": "cuit", "document_number": %s, "vat_condition_id": 1},
              "amounts": {"total": 121.00, "net": 100.00, "vat": 21.00},
              "vat_breakdown": [{"rate": "21", "taxable_base": 100.00, "amount": 21.00}]%s
            }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private EmitirFacturaUseCase emitirFactura;

    @MockitoBean
    private ConsultarFacturaUseCase consultarFactura;

    @MockitoBean
    private AutenticarApiKeyUseCase autenticar;

    @MockitoBean
    private com.facturacion.application.port.in.AutenticarPanelUseCase autenticarPanel;

    @MockitoBean
    private com.facturacion.application.port.in.LimitarUsoUseCase limitar;

    @MockitoBean
    private com.facturacion.application.port.in.AdministrarPlataformaUseCase plataforma;

    @MockitoBean
    private com.facturacion.application.port.in.ConectarAutoridadUseCase configuracion;

    @BeforeEach
    void preparar() {
        when(autenticar.autenticar(anyString())).thenReturn(Optional.empty());
        when(autenticar.autenticar(CLAVE)).thenReturn(Optional.of(CONTEXTO));
        when(limitar.api(any())).thenReturn(new com.facturacion.application.port.in.LimitarUsoUseCase.Consumo(
                true, 600, 599, java.time.Duration.ofSeconds(30)));
    }

    @Test
    void sinApiKeyResponde401ConFormatoDeError() throws Exception {
        mvc.perform(post("/v1/invoices").contentType(MediaType.APPLICATION_JSON).content(facturaA()))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Request-Id", startsWith("req_")))
                .andExpect(jsonPath("$.error.type").value("authentication_error"))
                .andExpect(jsonPath("$.error.code").value("api_key_missing"))
                .andExpect(jsonPath("$.error.request_id", startsWith("req_")));
    }

    @Test
    void conApiKeyInvalidaResponde401() throws Exception {
        mvc.perform(post("/v1/invoices").header("Authorization", "Bearer sk_test_" + "z".repeat(32))
                        .contentType(MediaType.APPLICATION_JSON).content(facturaA()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("api_key_invalid"));
    }

    @Test
    void unaFacturaAutorizadaResponde200EnSnakeCase() throws Exception {
        when(emitirFactura.emitir(any(), any())).thenReturn(resultado(EstadoFactura.AUTHORIZED, List.of()));

        crear(facturaA(), "clave-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ID.toString()))
                .andExpect(jsonPath("$.object").value("invoice"))
                .andExpect(jsonPath("$.status").value("authorized"))
                .andExpect(jsonPath("$.voucher_type").value("invoice_a"))
                .andExpect(jsonPath("$.number").value(42))
                .andExpect(jsonPath("$.cae").value("76451234567890"))
                .andExpect(jsonPath("$.cae_due_date").value("2026-11-17"))
                .andExpect(jsonPath("$.authority_observations").isArray());

        ArgumentCaptor<EmitirFacturaCommand> comando = ArgumentCaptor.forClass(EmitirFacturaCommand.class);
        verify(emitirFactura).emitir(eq(CONTEXTO), comando.capture());
        assertThat(comando.getValue().idempotencyKey()).isEqualTo("clave-1");
        assertThat(comando.getValue().datos()).isEqualTo(FacturasDePrueba.facturaA());
    }

    @Test
    void sinFechaSeUsaLaFechaActualDeArgentina() throws Exception {
        when(emitirFactura.emitir(any(), any())).thenReturn(resultado(EstadoFactura.AUTHORIZED, List.of()));

        crear(facturaA().replace("\"date\": \"2026-11-07\",", ""), null).andExpect(status().isOk());

        ArgumentCaptor<EmitirFacturaCommand> comando = ArgumentCaptor.forClass(EmitirFacturaCommand.class);
        verify(emitirFactura).emitir(eq(CONTEXTO), comando.capture());
        assertThat(comando.getValue().datos().fecha())
                .isEqualTo(LocalDate.now(ZoneId.of("America/Argentina/Buenos_Aires")));
        assertThat(comando.getValue().idempotencyKey()).isNull();
    }

    @Test
    void unRechazoDeAutoridadResponde400ConLosMotivosYLaFactura() throws Exception {
        List<MensajeAutoridad> errores = List.of(new MensajeAutoridad(10013, "Documento inválido"));
        when(emitirFactura.emitir(any(), any())).thenReturn(resultado(EstadoFactura.REJECTED, errores));

        crear(facturaA(), "clave-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.type").value("authority_error"))
                .andExpect(jsonPath("$.error.code").value("invoice_rejected"))
                .andExpect(jsonPath("$.error.authority_errors[0].code").value(10013))
                .andExpect(jsonPath("$.error.authority_errors[0].message").value("Documento inválido"))
                .andExpect(jsonPath("$.error.invoice.status").value("rejected"))
                .andExpect(jsonPath("$.error.invoice.number").doesNotExist());
    }

    @Test
    void unaFacturaParaReconciliarResponde202() throws Exception {
        when(emitirFactura.emitir(any(), any())).thenReturn(resultado(EstadoFactura.RECONCILING, List.of()));

        crear(facturaA(), "clave-1")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("reconciling"));
    }

    @Test
    void unCuitInvalidoIndicaElCampoConElNombreDelJson() throws Exception {
        crear(facturaA("20111111113", ""), "clave-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.type").value("invalid_request_error"))
                .andExpect(jsonPath("$.error.code").value("parameter_invalid"))
                .andExpect(jsonPath("$.error.param").value("receiver.document_number"));
    }

    @Test
    void unCampoObligatorioFaltanteSeInformaComoParameterMissing() throws Exception {
        crear(facturaA().replace("\"voucher_type\": \"invoice_a\",", ""), "clave-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("parameter_missing"))
                .andExpect(jsonPath("$.error.param").value("voucher_type"));
    }

    @Test
    void sinPuntoDeVentaSeUsaElPorDefectoDelAmbiente() throws Exception {
        when(configuracion.puntoVentaPorDefecto(CONTEXTO.tenantId(), Ambiente.TEST)).thenReturn(Optional.of(1));
        when(emitirFactura.emitir(any(), any())).thenReturn(resultado(EstadoFactura.AUTHORIZED, List.of()));

        crear(facturaA().replace("\"point_of_sale\": 1,", ""), "clave-1").andExpect(status().isOk());

        ArgumentCaptor<EmitirFacturaCommand> comando = ArgumentCaptor.forClass(EmitirFacturaCommand.class);
        verify(emitirFactura).emitir(eq(CONTEXTO), comando.capture());
        assertThat(comando.getValue().datos()).isEqualTo(FacturasDePrueba.facturaA());
    }

    @Test
    void sinPuntoDeVentaNiPorDefectoSeIndicaElCampo() throws Exception {
        when(configuracion.puntoVentaPorDefecto(any(), any())).thenReturn(Optional.empty());

        crear(facturaA().replace("\"point_of_sale\": 1,", ""), "clave-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("point_of_sale"));
    }

    @Test
    void unCampoDesconocidoSeRechaza() throws Exception {
        crear(facturaA("20111111112", ", \"discount\": 5"), "clave-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("parameter_unknown"))
                .andExpect(jsonPath("$.error.param").value("discount"));
    }

    @Test
    void unValorDeEnumInvalidoIndicaElCampo() throws Exception {
        crear(facturaA().replace("\"rate\": \"21\"", "\"rate\": \"22\""), "clave-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("parameter_invalid"))
                .andExpect(jsonPath("$.error.param").value("vat_breakdown[0].rate"));
    }

    @Test
    void unJsonMalformadoSeInformaComoTal() throws Exception {
        crear("{\"point_of_sale\": ", "clave-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("invalid_json"));
    }

    @Test
    void reutilizarUnaClaveConOtrosDatosResponde409() throws Exception {
        when(emitirFactura.emitir(any(), any())).thenThrow(new IdempotenciaConflictoException("clave-1"));

        crear(facturaA(), "clave-1")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.type").value("idempotency_error"))
                .andExpect(jsonPath("$.error.code").value("idempotency_key_reused"));
    }

    @Test
    void autoridadNoDisponibleResponde503ConRetryAfter() throws Exception {
        when(emitirFactura.emitir(any(), any())).thenThrow(new FacturacionAutoridadException(
                FacturacionAutoridadException.Motivo.AUTORIDAD_NO_DISPONIBLE, "caído"));

        crear(facturaA(), "clave-1")
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.error.code").value("authority_unavailable"));
    }

    @Test
    void unCertificadoInvalidoResponde400SinDetallesDeSoap() throws Exception {
        when(emitirFactura.emitir(any(), any())).thenThrow(new AutenticacionAutoridadException(
                AutenticacionAutoridadException.Motivo.CREDENCIAL_INVALIDA, "cms.cert.expired", "El certificado venció", null));

        crear(facturaA(), "clave-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("certificate_invalid"))
                .andExpect(jsonPath("$.error.message").value("El certificado venció"));
    }

    @Test
    void unErrorInesperadoNoExponeDetalles() throws Exception {
        when(emitirFactura.emitir(any(), any())).thenThrow(new IllegalStateException("password=secreta"));

        crear(facturaA(), "clave-1")
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("internal_error"))
                .andExpect(jsonPath("$.error.message", startsWith("Error interno")));
    }

    @Test
    void consultaUnaFactura() throws Exception {
        when(consultarFactura.obtener(CONTEXTO, ID)).thenReturn(resultado(EstadoFactura.AUTHORIZED, List.of()));

        mvc.perform(get("/v1/invoices/" + ID).header("Authorization", "Bearer " + CLAVE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("authorized"))
                .andExpect(jsonPath("$.cae").value("76451234567890"));
    }

    @Test
    void unaFacturaInexistenteOConIdInvalidoResponde404() throws Exception {
        when(consultarFactura.obtener(CONTEXTO, ID)).thenThrow(new FacturaNoEncontradaException(ID));

        mvc.perform(get("/v1/invoices/" + ID).header("Authorization", "Bearer " + CLAVE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("resource_missing"));
        mvc.perform(get("/v1/invoices/no-es-un-uuid").header("Authorization", "Bearer " + CLAVE))
                .andExpect(status().isNotFound());
    }

    private ResultActions crear(String cuerpo, String idempotencyKey) throws Exception {
        var pedido = post("/v1/invoices")
                .header("Authorization", "Bearer " + CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
        if (idempotencyKey != null) {
            pedido.header("Idempotency-Key", idempotencyKey);
        }
        return mvc.perform(pedido);
    }

    private static String facturaA() {
        return facturaA("20111111112", "");
    }

    private static String facturaA(String cuitReceptor, String extra) {
        return FACTURA_A.formatted(cuitReceptor, extra);
    }

    private static ResultadoEmision resultado(EstadoFactura estado, List<MensajeAutoridad> errores) {
        boolean autorizada = estado == EstadoFactura.AUTHORIZED;
        return new ResultadoEmision(ID, estado, 1, TipoComprobante.FACTURA_A, autorizada ? 42L : null,
                autorizada ? "76451234567890" : null, autorizada ? LocalDate.of(2026, 11, 17) : null,
                List.of(), errores);
    }
}
