package com.facturacion.infrastructure.autoridad.wsfe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.application.port.out.FacturacionAutoridadException;
import com.facturacion.application.port.out.FacturacionAutoridadException.Motivo;
import com.facturacion.application.port.out.FacturacionAutoridadPort.ComprobanteRegistrado;
import com.facturacion.application.port.out.FacturacionAutoridadPort.RespuestaCae;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.TicketAcceso;
import com.facturacion.domain.factura.MensajeAutoridad;
import com.facturacion.domain.factura.TipoComprobante;
import com.facturacion.support.FacturasDePrueba;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ws.transport.http.HttpComponents5MessageSender;

/** Ejercita el transporte HTTP real contra un servidor local que imita WSFEv1. */
class WsfeSoapClientTest {

    private static final TicketAcceso TICKET = new TicketAcceso(
            "TOKEN", "SIGN", Instant.now(), Instant.now().plus(Duration.ofHours(12)));
    private static final CredencialDescifrada CREDENCIAL = new CredencialDescifrada(
            UUID.randomUUID(), UUID.randomUUID(), Ambiente.TEST, 20999999995L, new byte[0], new byte[0], new byte[32]);

    private HttpServer servidor;
    private HttpComponents5MessageSender sender;
    private WsfeSoapClient client;
    private final AtomicReference<String> cuerpoRecibido = new AtomicReference<>();
    private final AtomicReference<String> soapActionRecibida = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String respuesta;

    @BeforeEach
    void iniciar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        servidor.createContext("/", this::responder);
        servidor.start();
        URI base = URI.create("http://localhost:" + servidor.getAddress().getPort() + "/wsfev1/service.asmx");
        WsfeProperties properties = new WsfeProperties(new WsfeProperties.Endpoints(base, base),
                Duration.ofSeconds(2), Duration.ofSeconds(2), Duration.ofSeconds(1), Duration.ofMillis(10));

        WsfeConfiguration configuracion = new WsfeConfiguration();
        var marshaller = configuracion.wsfeMarshaller();
        marshaller.afterPropertiesSet();
        sender = configuracion.wsfeMessageSender(properties);
        sender.afterPropertiesSet();
        client = new WsfeSoapClient(configuracion.wsfeWebServiceTemplate(marshaller, sender), properties);
    }

    @AfterEach
    void detener() throws Exception {
        sender.destroy();
        servidor.stop(0);
    }

    @Test
    void mapeaLaFacturaAFECAESolicitarYLeeElCae() {
        respuesta = sobre("""
                <FECAESolicitarResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FECAESolicitarResult>
                  <FeCabResp><Cuit>20999999995</Cuit><PtoVta>1</PtoVta><CbteTipo>1</CbteTipo>
                    <FchProceso>20261107120000</FchProceso><CantReg>1</CantReg><Resultado>A</Resultado></FeCabResp>
                  <FeDetResp><FECAEDetResponse>
                    <Concepto>1</Concepto><DocTipo>80</DocTipo><DocNro>20111111112</DocNro>
                    <CbteDesde>42</CbteDesde><CbteHasta>42</CbteHasta><CbteFch>20261107</CbteFch>
                    <Resultado>A</Resultado>
                    <Observaciones><Obs><Code>10217</Code><Msg>Observación informativa</Msg></Obs></Observaciones>
                    <CAE>76451234567890</CAE><CAEFchVto>20261117</CAEFchVto>
                  </FECAEDetResponse></FeDetResp>
                </FECAESolicitarResult></FECAESolicitarResponse>
                """);

        RespuestaCae cae = client.solicitarCae(TICKET, CREDENCIAL, FacturasDePrueba.facturaA(), 42);

        assertThat(cae.aprobada()).isTrue();
        assertThat(cae.cae()).isEqualTo("76451234567890");
        assertThat(cae.caeVencimiento()).isEqualTo(LocalDate.of(2026, 11, 17));
        assertThat(cae.observaciones()).containsExactly(new MensajeAutoridad(10217, "Observación informativa"));

        assertThat(soapActionRecibida.get()).isEqualTo("\"http://ar.gov.afip.dif.FEV1/FECAESolicitar\"");
        assertThat(cuerpoRecibido.get())
                .contains("Token>TOKEN</", "Sign>SIGN</", "Cuit>20999999995</")
                .contains("CbteDesde>42</", "CbteHasta>42</", "CbteFch>20261107</", "CbteTipo>1</")
                .contains("DocTipo>80</", "DocNro>20111111112</", "CondicionIVAReceptorId>1</")
                .contains("ImpTotal>121.0</", "ImpNeto>100.0</", "ImpIVA>21.0</", "MonId>PES</")
                .contains("Id>5</", "BaseImp>100.0</")
                .doesNotContain("FchServDesde", "CbtesAsoc");
    }

    @Test
    void unRechazoVuelveComoRespuestaConLosErroresDeAutoridad() {
        respuesta = sobre("""
                <FECAESolicitarResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FECAESolicitarResult>
                  <FeCabResp><Resultado>R</Resultado></FeCabResp>
                  <FeDetResp><FECAEDetResponse><CbteDesde>42</CbteDesde><Resultado>R</Resultado>
                    <Observaciones><Obs><Code>10013</Code><Msg>Documento del receptor inválido</Msg></Obs></Observaciones>
                  </FECAEDetResponse></FeDetResp>
                  <Errors><Err><Code>10016</Code><Msg>Número no correlativo</Msg></Err></Errors>
                </FECAESolicitarResult></FECAESolicitarResponse>
                """);

        RespuestaCae cae = client.solicitarCae(TICKET, CREDENCIAL, FacturasDePrueba.facturaA(), 42);

        assertThat(cae.aprobada()).isFalse();
        assertThat(cae.cae()).isNull();
        assertThat(cae.errores()).containsExactly(new MensajeAutoridad(10016, "Número no correlativo"));
        assertThat(cae.observaciones()).containsExactly(new MensajeAutoridad(10013, "Documento del receptor inválido"));
    }

    @Test
    void unErrorInternoDeAutoridadGarantizaQueNoSeEmitio() {
        respuesta = erroresCae(501, "Error interno de base de datos");

        assertFallaCae(Motivo.AUTORIDAD_NO_DISPONIBLE);
    }

    @Test
    void unTicketRechazadoEsErrorDeAutenticacion() {
        respuesta = erroresCae(600, "No se corresponden token y firma");

        assertFallaCae(Motivo.AUTENTICACION_RECHAZADA);
    }

    @Test
    void sinRespuestaAlPedirCaeElResultadoEsIncierto() {
        servidor.stop(0);

        assertFallaCae(Motivo.RESULTADO_INCIERTO);
    }

    @Test
    void unSoapFaultAlPedirCaeEsIncierto() {
        status = 500;
        respuesta = sobre("""
                <soap:Fault><faultcode>soap:Server</faultcode><faultstring>Server was unable</faultstring></soap:Fault>
                """);

        assertFallaCae(Motivo.RESULTADO_INCIERTO);
    }

    @Test
    void leeElUltimoComprobanteAutorizado() {
        respuesta = sobre("""
                <FECompUltimoAutorizadoResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FECompUltimoAutorizadoResult>
                  <PtoVta>1</PtoVta><CbteTipo>1</CbteTipo><CbteNro>41</CbteNro>
                </FECompUltimoAutorizadoResult></FECompUltimoAutorizadoResponse>
                """);

        assertThat(client.ultimoAutorizado(TICKET, CREDENCIAL, 1, TipoComprobante.FACTURA_A)).isEqualTo(41);
        assertThat(soapActionRecibida.get()).contains("FECompUltimoAutorizado");
    }

    @Test
    void unaConsultaSinConexionEsIndisponibilidadNoIncertidumbre() {
        servidor.stop(0);

        assertThatThrownBy(() -> client.ultimoAutorizado(TICKET, CREDENCIAL, 1, TipoComprobante.FACTURA_A))
                .isInstanceOfSatisfying(FacturacionAutoridadException.class,
                        e -> assertThat(e.motivo()).isEqualTo(Motivo.AUTORIDAD_NO_DISPONIBLE));
    }

    @Test
    void consultarUnComprobanteInexistenteDevuelveVacio() {
        respuesta = sobre("""
                <FECompConsultarResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FECompConsultarResult>
                  <Errors><Err><Code>602</Code><Msg>No existen datos en nuestros registros</Msg></Err></Errors>
                </FECompConsultarResult></FECompConsultarResponse>
                """);

        assertThat(client.consultar(TICKET, CREDENCIAL, 1, TipoComprobante.FACTURA_A, 42)).isEmpty();
    }

    @Test
    void consultarUnComprobanteAutorizadoDevuelveSusDatos() {
        respuesta = sobre("""
                <FECompConsultarResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FECompConsultarResult><ResultGet>
                  <Concepto>1</Concepto><DocTipo>80</DocTipo><DocNro>20111111112</DocNro>
                  <CbteDesde>42</CbteDesde><CbteHasta>42</CbteHasta><CbteFch>20261107</CbteFch>
                  <ImpTotal>121</ImpTotal><Resultado>A</Resultado>
                  <CodAutorizacion>76451234567890</CodAutorizacion><EmisionTipo>CAE</EmisionTipo>
                  <FchVto>20261117</FchVto><PtoVta>1</PtoVta><CbteTipo>1</CbteTipo>
                </ResultGet></FECompConsultarResult></FECompConsultarResponse>
                """);

        Optional<ComprobanteRegistrado> registrado =
                client.consultar(TICKET, CREDENCIAL, 1, TipoComprobante.FACTURA_A, 42);

        assertThat(registrado).contains(new ComprobanteRegistrado(42, 80, 20111111112L,
                LocalDate.of(2026, 11, 7), new java.math.BigDecimal("121.0"), "76451234567890",
                LocalDate.of(2026, 11, 17)));
        assertThat(cuerpoRecibido.get()).contains("CbteNro>42</");
    }

    @Test
    void leeLosPuntosDeVentaYSuEstado() {
        respuesta = sobre("""
                <FEParamGetPtosVentaResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FEParamGetPtosVentaResult><ResultGet>
                  <PtoVenta><Nro>1</Nro><EmisionTipo>CAE - Ws</EmisionTipo><Bloqueado>N</Bloqueado><FchBaja>NULL</FchBaja></PtoVenta>
                  <PtoVenta><Nro>2</Nro><EmisionTipo>CAE - Ws</EmisionTipo><Bloqueado>S</Bloqueado><FchBaja>NULL</FchBaja></PtoVenta>
                  <PtoVenta><Nro>3</Nro><EmisionTipo>CAE - Ws</EmisionTipo><Bloqueado>N</Bloqueado><FchBaja>20250101</FchBaja></PtoVenta>
                </ResultGet></FEParamGetPtosVentaResult></FEParamGetPtosVentaResponse>
                """);

        var puntos = client.puntosVenta(TICKET, CREDENCIAL);

        assertThat(puntos).extracting(p -> p.numero()).containsExactly(1, 2, 3);
        assertThat(puntos).extracting(p -> p.habilitado()).containsExactly(true, false, false);
        assertThat(puntos.get(2).baja()).isEqualTo(LocalDate.of(2025, 1, 1));
        assertThat(soapActionRecibida.get()).contains("FEParamGetPtosVenta");
    }

    @Test
    void sinPuntosDeVentaDevuelveListaVacia() {
        respuesta = sobre("""
                <FEParamGetPtosVentaResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FEParamGetPtosVentaResult>
                  <Errors><Err><Code>602</Code><Msg>Sin Resultados</Msg></Err></Errors>
                </FEParamGetPtosVentaResult></FEParamGetPtosVentaResponse>
                """);

        assertThat(client.puntosVenta(TICKET, CREDENCIAL)).isEmpty();
    }

    @Test
    void puntosDeVentaConCuitNoRepresentadoEsErrorDeAutenticacion() {
        respuesta = sobre("""
                <FEParamGetPtosVentaResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FEParamGetPtosVentaResult>
                  <Errors><Err><Code>600</Code><Msg>ValidacionDeToken: No aparecio CUIT en lista de relaciones</Msg></Err></Errors>
                </FEParamGetPtosVentaResult></FEParamGetPtosVentaResponse>
                """);

        assertThatThrownBy(() -> client.puntosVenta(TICKET, CREDENCIAL))
                .isInstanceOfSatisfying(FacturacionAutoridadException.class,
                        e -> assertThat(e.motivo()).isEqualTo(Motivo.AUTENTICACION_RECHAZADA));
    }

    private void assertFallaCae(Motivo motivo) {
        assertThatThrownBy(() -> client.solicitarCae(TICKET, CREDENCIAL, FacturasDePrueba.facturaA(), 42))
                .isInstanceOfSatisfying(FacturacionAutoridadException.class, e -> assertThat(e.motivo()).isEqualTo(motivo));
    }

    private static String erroresCae(int codigo, String mensaje) {
        return sobre("""
                <FECAESolicitarResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FECAESolicitarResult>
                  <Errors><Err><Code>%d</Code><Msg>%s</Msg></Err></Errors>
                </FECAESolicitarResult></FECAESolicitarResponse>
                """.formatted(codigo, mensaje));
    }

    private static String sobre(String cuerpo) {
        return """
                <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body>%s</soap:Body></soap:Envelope>
                """.formatted(cuerpo);
    }

    private void responder(HttpExchange intercambio) throws IOException {
        soapActionRecibida.set(intercambio.getRequestHeaders().getFirst("SOAPAction"));
        cuerpoRecibido.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        byte[] cuerpo = respuesta.getBytes(StandardCharsets.UTF_8);
        intercambio.getResponseHeaders().set("Content-Type", "text/xml; charset=utf-8");
        intercambio.sendResponseHeaders(status, cuerpo.length);
        intercambio.getResponseBody().write(cuerpo);
        intercambio.close();
    }
}
