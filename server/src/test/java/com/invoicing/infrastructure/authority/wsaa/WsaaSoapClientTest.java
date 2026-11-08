package com.invoicing.infrastructure.authority.wsaa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.AuthorityAuthenticationException.Reason;
import com.invoicing.domain.certificate.Environment;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ws.transport.http.HttpComponents5MessageSender;

/** Usa un servidor HTTP local para ejercitar el transporte real, no solo el mapeo. */
class WsaaSoapClientTest {

    private HttpServer server;
    private WsaaSoapClient client;
    private HttpComponents5MessageSender sender;
    private final AtomicReference<String> receivedPath = new AtomicReference<>();
    private final AtomicReference<String> receivedBody = new AtomicReference<>();
    private final AtomicReference<String> receivedSoapAction = new AtomicReference<>();
    private volatile Response response;

    private record Response(int status, String contentType, String body) {
    }

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", this::respond);
        server.start();
        URI base = URI.create("http://localhost:" + server.getAddress().getPort());
        WsaaProperties properties = WsaaTestProperties.withEndpoints(base.resolve("/homo"), base.resolve("/prod"));

        WsaaConfiguration settings = new WsaaConfiguration();
        var marshaller = settings.wsaaMarshaller();
        marshaller.afterPropertiesSet();
        sender = settings.wsaaMessageSender(properties);
        sender.afterPropertiesSet();
        client = new WsaaSoapClient(settings.wsaaWebServiceTemplate(marshaller, sender), properties);
    }

    @AfterEach
    void stop() throws Exception {
        sender.destroy();
        server.stop(0);
    }

    @Test
    void sendsTheCmsToTheEnvironmentEndpointAndReturnsTheXml() {
        response = new Response(200, "text/xml; charset=utf-8", """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/">
                  <soapenv:Body>
                    <loginCmsResponse xmlns="http://wsaa.view.sua.dvadac.desein.afip.gov">
                      <loginCmsReturn>&lt;loginTicketResponse/&gt;</loginCmsReturn>
                    </loginCmsResponse>
                  </soapenv:Body>
                </soapenv:Envelope>
                """);

        assertThat(client.loginCms(Environment.LIVE, "Q01TLWJhc2U2NA==")).isEqualTo("<loginTicketResponse/>");

        assertThat(receivedPath.get()).isEqualTo("/prod");
        assertThat(receivedSoapAction.get()).isEqualTo("\"\"");
        assertThat(receivedBody.get())
                .contains("http://wsaa.view.sua.dvadac.desein.afip.gov")
                .contains("in0>Q01TLWJhc2U2NA==</");
    }

    @ParameterizedTest
    @CsvSource({
            "coe.notAuthorized, SERVICE_NOT_AUTHORIZED",
            "coe.alreadyAuthenticated, TICKET_ALREADY_ISSUED",
            "cms.cert.expired, INVALID_CREDENTIAL",
            "cms.sign.invalid, INVALID_CREDENTIAL",
            "xml.generationTime.invalid, REQUEST_REJECTED",
            "wsn.notFound, REQUEST_REJECTED",
            "wsn.unavailable, AUTHORITY_UNAVAILABLE",
            "wsaa.unavailable, AUTHORITY_UNAVAILABLE",
            "wsaa.internalError, AUTHORITY_UNAVAILABLE",
            "code.new, REQUEST_REJECTED"
    })
    void translatesSoapFaults(String code, Reason reason) {
        response = new Response(500, "text/xml; charset=utf-8", """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/">
                  <soapenv:Body>
                    <soapenv:Fault>
                      <faultcode xmlns:ns1="http://xml.apache.org/axis/">ns1:%s</faultcode>
                      <faultstring>Detalle del error</faultstring>
                    </soapenv:Fault>
                  </soapenv:Body>
                </soapenv:Envelope>
                """.formatted(code));

        assertThatThrownBy(() -> client.loginCms(Environment.TEST, "cms"))
                .isInstanceOfSatisfying(AuthorityAuthenticationException.class, e -> {
                    assertThat(e.reason()).isEqualTo(reason);
                    assertThat(e.authorityCode()).isEqualTo(code);
                })
                .hasMessageContaining("Detalle del error");
    }

    @Test
    void proxyErrorPageIsUnavailability() {
        response = new Response(503, "text/html", "<html>Service Unavailable</html>");

        assertFails(Reason.AUTHORITY_UNAVAILABLE);
    }

    @Test
    void serverDownIsUnavailability() {
        server.stop(0);

        assertFails(Reason.AUTHORITY_UNAVAILABLE);
    }

    @Test
    void readTimeoutIsUnavailability() {
        response = new Response(-1, null, null);

        assertFails(Reason.AUTHORITY_UNAVAILABLE);
    }

    @Test
    void unexpectedXmlIsAnInvalidResponse() {
        response = new Response(200, "text/xml", """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/">
                  <soapenv:Body><otro xmlns="urn:x"/></soapenv:Body>
                </soapenv:Envelope>
                """);

        assertFails(Reason.INVALID_RESPONSE);
    }

    private void assertFails(Reason reason) {
        assertThatThrownBy(() -> client.loginCms(Environment.TEST, "cms"))
                .isInstanceOfSatisfying(AuthorityAuthenticationException.class,
                        e -> assertThat(e.reason()).isEqualTo(reason));
    }

    private void respond(HttpExchange exchange) throws IOException {
        receivedPath.set(exchange.getRequestURI().getPath());
        receivedSoapAction.set(exchange.getRequestHeaders().getFirst("SOAPAction"));
        receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        if (response.status() < 0) {
            try {
                Thread.sleep(1_500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
            return;
        }
        byte[] body = response.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", response.contentType());
        exchange.sendResponseHeaders(response.status(), body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
