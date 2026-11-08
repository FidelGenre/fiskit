package com.invoicing.infrastructure.authority.wsfe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.port.out.AuthorityInvoicingException;
import com.invoicing.application.port.out.AuthorityInvoicingException.Reason;
import com.invoicing.application.port.out.AuthorityInvoicingPort.RegisteredVoucher;
import com.invoicing.application.port.out.AuthorityInvoicingPort.CaeResponse;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.support.TestInvoices;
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

/** Exercises the real HTTP transport against a local server that mimics WSFEv1. */
class WsfeSoapClientTest {

    private static final AccessTicket TICKET = new AccessTicket(
            "TOKEN", "SIGN", Instant.now(), Instant.now().plus(Duration.ofHours(12)));
    private static final DecryptedCredential CREDENTIAL = new DecryptedCredential(
            UUID.randomUUID(), UUID.randomUUID(), Environment.TEST, 20999999995L, new byte[0], new byte[0], new byte[32]);

    private HttpServer server;
    private HttpComponents5MessageSender sender;
    private WsfeSoapClient client;
    private final AtomicReference<String> receivedBody = new AtomicReference<>();
    private final AtomicReference<String> receivedSoapAction = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String response;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", this::respond);
        server.start();
        URI base = URI.create("http://localhost:" + server.getAddress().getPort() + "/wsfev1/service.asmx");
        WsfeProperties properties = new WsfeProperties(new WsfeProperties.Endpoints(base, base),
                Duration.ofSeconds(2), Duration.ofSeconds(2), Duration.ofSeconds(1), Duration.ofMillis(10));

        WsfeConfiguration settings = new WsfeConfiguration();
        var marshaller = settings.wsfeMarshaller();
        marshaller.afterPropertiesSet();
        sender = settings.wsfeMessageSender(properties);
        sender.afterPropertiesSet();
        client = new WsfeSoapClient(settings.wsfeWebServiceTemplate(marshaller, sender), properties);
    }

    @AfterEach
    void stop() throws Exception {
        sender.destroy();
        server.stop(0);
    }

    @Test
    void mapsTheInvoiceToFECAESolicitarAndReadsTheCae() {
        response = envelope("""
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

        CaeResponse cae = client.requestCae(TICKET, CREDENTIAL, TestInvoices.invoiceA(), 42);

        assertThat(cae.approved()).isTrue();
        assertThat(cae.cae()).isEqualTo("76451234567890");
        assertThat(cae.caeDueDate()).isEqualTo(LocalDate.of(2026, 11, 17));
        assertThat(cae.observations()).containsExactly(new AuthorityMessage(10217, "Observación informativa"));

        assertThat(receivedSoapAction.get()).isEqualTo("\"http://ar.gov.afip.dif.FEV1/FECAESolicitar\"");
        assertThat(receivedBody.get())
                .contains("Token>TOKEN</", "Sign>SIGN</", "Cuit>20999999995</")
                .contains("CbteDesde>42</", "CbteHasta>42</", "CbteFch>20261107</", "CbteTipo>1</")
                .contains("DocTipo>80</", "DocNro>20111111112</", "CondicionIVAReceptorId>1</")
                .contains("ImpTotal>121.0</", "ImpNeto>100.0</", "ImpIVA>21.0</", "MonId>PES</")
                .contains("Id>5</", "BaseImp>100.0</")
                .doesNotContain("FchServDesde", "CbtesAsoc");
    }

    @Test
    void rejectionComesBackAsAResponseWithAuthorityErrors() {
        response = envelope("""
                <FECAESolicitarResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FECAESolicitarResult>
                  <FeCabResp><Resultado>R</Resultado></FeCabResp>
                  <FeDetResp><FECAEDetResponse><CbteDesde>42</CbteDesde><Resultado>R</Resultado>
                    <Observaciones><Obs><Code>10013</Code><Msg>Documento del receptor inválido</Msg></Obs></Observaciones>
                  </FECAEDetResponse></FeDetResp>
                  <Errors><Err><Code>10016</Code><Msg>Número no correlativo</Msg></Err></Errors>
                </FECAESolicitarResult></FECAESolicitarResponse>
                """);

        CaeResponse cae = client.requestCae(TICKET, CREDENTIAL, TestInvoices.invoiceA(), 42);

        assertThat(cae.approved()).isFalse();
        assertThat(cae.cae()).isNull();
        assertThat(cae.errors()).containsExactly(new AuthorityMessage(10016, "Número no correlativo"));
        assertThat(cae.observations()).containsExactly(new AuthorityMessage(10013, "Documento del receptor inválido"));
    }

    @Test
    void authorityInternalErrorGuaranteesNothingWasIssued() {
        response = caeErrors(501, "Error interno de base de datos");

        assertFailsCae(Reason.AUTHORITY_UNAVAILABLE);
    }

    @Test
    void rejectedTicketIsAnAuthenticationError() {
        response = caeErrors(600, "No se corresponden token y firma");

        assertFailsCae(Reason.AUTHENTICATION_REJECTED);
    }

    @Test
    void noResponseWhenRequestingCaeIsUncertain() {
        server.stop(0);

        assertFailsCae(Reason.UNCERTAIN_RESULT);
    }

    @Test
    void soapFaultWhenRequestingCaeIsUncertain() {
        status = 500;
        response = envelope("""
                <soap:Fault><faultcode>soap:Server</faultcode><faultstring>Server was unable</faultstring></soap:Fault>
                """);

        assertFailsCae(Reason.UNCERTAIN_RESULT);
    }

    @Test
    void readsTheLastAuthorizedVoucher() {
        response = envelope("""
                <FECompUltimoAutorizadoResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FECompUltimoAutorizadoResult>
                  <PtoVta>1</PtoVta><CbteTipo>1</CbteTipo><CbteNro>41</CbteNro>
                </FECompUltimoAutorizadoResult></FECompUltimoAutorizadoResponse>
                """);

        assertThat(client.lastAuthorized(TICKET, CREDENTIAL, 1, VoucherKind.INVOICE_A)).isEqualTo(41);
        assertThat(receivedSoapAction.get()).contains("FECompUltimoAutorizado");
    }

    @Test
    void queryWithoutConnectionIsUnavailabilityNotUncertainty() {
        server.stop(0);

        assertThatThrownBy(() -> client.lastAuthorized(TICKET, CREDENTIAL, 1, VoucherKind.INVOICE_A))
                .isInstanceOfSatisfying(AuthorityInvoicingException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.AUTHORITY_UNAVAILABLE));
    }

    @Test
    void queryingAMissingVoucherReturnsEmpty() {
        response = envelope("""
                <FECompConsultarResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FECompConsultarResult>
                  <Errors><Err><Code>602</Code><Msg>No existen datos en nuestros registros</Msg></Err></Errors>
                </FECompConsultarResult></FECompConsultarResponse>
                """);

        assertThat(client.query(TICKET, CREDENTIAL, 1, VoucherKind.INVOICE_A, 42)).isEmpty();
    }

    @Test
    void queryingAnAuthorizedVoucherReturnsItsData() {
        response = envelope("""
                <FECompConsultarResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FECompConsultarResult><ResultGet>
                  <Concepto>1</Concepto><DocTipo>80</DocTipo><DocNro>20111111112</DocNro>
                  <CbteDesde>42</CbteDesde><CbteHasta>42</CbteHasta><CbteFch>20261107</CbteFch>
                  <ImpTotal>121</ImpTotal><Resultado>A</Resultado>
                  <CodAutorizacion>76451234567890</CodAutorizacion><EmisionTipo>CAE</EmisionTipo>
                  <FchVto>20261117</FchVto><PtoVta>1</PtoVta><CbteTipo>1</CbteTipo>
                </ResultGet></FECompConsultarResult></FECompConsultarResponse>
                """);

        Optional<RegisteredVoucher> registered =
                client.query(TICKET, CREDENTIAL, 1, VoucherKind.INVOICE_A, 42);

        assertThat(registered).contains(new RegisteredVoucher(42, 80, 20111111112L,
                LocalDate.of(2026, 11, 7), new java.math.BigDecimal("121.0"), "76451234567890",
                LocalDate.of(2026, 11, 17)));
        assertThat(receivedBody.get()).contains("CbteNro>42</");
    }

    @Test
    void readsThePointsOfSaleAndTheirStatus() {
        response = envelope("""
                <FEParamGetPtosVentaResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FEParamGetPtosVentaResult><ResultGet>
                  <PtoVenta><Nro>1</Nro><EmisionTipo>CAE - Ws</EmisionTipo><Bloqueado>N</Bloqueado><FchBaja>NULL</FchBaja></PtoVenta>
                  <PtoVenta><Nro>2</Nro><EmisionTipo>CAE - Ws</EmisionTipo><Bloqueado>S</Bloqueado><FchBaja>NULL</FchBaja></PtoVenta>
                  <PtoVenta><Nro>3</Nro><EmisionTipo>CAE - Ws</EmisionTipo><Bloqueado>N</Bloqueado><FchBaja>20250101</FchBaja></PtoVenta>
                </ResultGet></FEParamGetPtosVentaResult></FEParamGetPtosVentaResponse>
                """);

        var points = client.pointsOfSale(TICKET, CREDENTIAL);

        assertThat(points).extracting(p -> p.number()).containsExactly(1, 2, 3);
        assertThat(points).extracting(p -> p.enabled()).containsExactly(true, false, false);
        assertThat(points.get(2).dropped()).isEqualTo(LocalDate.of(2025, 1, 1));
        assertThat(receivedSoapAction.get()).contains("FEParamGetPtosVenta");
    }

    @Test
    void withoutPointsOfSaleReturnsAnEmptyList() {
        response = envelope("""
                <FEParamGetPtosVentaResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FEParamGetPtosVentaResult>
                  <Errors><Err><Code>602</Code><Msg>Sin Resultados</Msg></Err></Errors>
                </FEParamGetPtosVentaResult></FEParamGetPtosVentaResponse>
                """);

        assertThat(client.pointsOfSale(TICKET, CREDENTIAL)).isEmpty();
    }

    @Test
    void pointsOfSaleWithUnrepresentedCuitIsAnAuthenticationError() {
        response = envelope("""
                <FEParamGetPtosVentaResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FEParamGetPtosVentaResult>
                  <Errors><Err><Code>600</Code><Msg>ValidacionDeToken: No aparecio CUIT en lista de relaciones</Msg></Err></Errors>
                </FEParamGetPtosVentaResult></FEParamGetPtosVentaResponse>
                """);

        assertThatThrownBy(() -> client.pointsOfSale(TICKET, CREDENTIAL))
                .isInstanceOfSatisfying(AuthorityInvoicingException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.AUTHENTICATION_REJECTED));
    }

    private void assertFailsCae(Reason reason) {
        assertThatThrownBy(() -> client.requestCae(TICKET, CREDENTIAL, TestInvoices.invoiceA(), 42))
                .isInstanceOfSatisfying(AuthorityInvoicingException.class, e -> assertThat(e.reason()).isEqualTo(reason));
    }

    private static String caeErrors(int code, String message) {
        return envelope("""
                <FECAESolicitarResponse xmlns="http://ar.gov.afip.dif.FEV1/"><FECAESolicitarResult>
                  <Errors><Err><Code>%d</Code><Msg>%s</Msg></Err></Errors>
                </FECAESolicitarResult></FECAESolicitarResponse>
                """.formatted(code, message));
    }

    private static String envelope(String body) {
        return """
                <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body>%s</soap:Body></soap:Envelope>
                """.formatted(body);
    }

    private void respond(HttpExchange exchange) throws IOException {
        receivedSoapAction.set(exchange.getRequestHeaders().getFirst("SOAPAction"));
        receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        byte[] body = response.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/xml; charset=utf-8");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
