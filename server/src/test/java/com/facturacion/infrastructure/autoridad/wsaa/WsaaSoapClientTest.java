package com.facturacion.infrastructure.autoridad.wsaa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo;
import com.facturacion.domain.certificado.Ambiente;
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

    private HttpServer servidor;
    private WsaaSoapClient client;
    private HttpComponents5MessageSender sender;
    private final AtomicReference<String> rutaRecibida = new AtomicReference<>();
    private final AtomicReference<String> cuerpoRecibido = new AtomicReference<>();
    private final AtomicReference<String> soapActionRecibida = new AtomicReference<>();
    private volatile Respuesta respuesta;

    private record Respuesta(int status, String contentType, String cuerpo) {
    }

    @BeforeEach
    void iniciar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        servidor.createContext("/", this::responder);
        servidor.start();
        URI base = URI.create("http://localhost:" + servidor.getAddress().getPort());
        WsaaProperties properties = WsaaTestProperties.conEndpoints(base.resolve("/homo"), base.resolve("/prod"));

        WsaaConfiguration configuracion = new WsaaConfiguration();
        var marshaller = configuracion.wsaaMarshaller();
        marshaller.afterPropertiesSet();
        sender = configuracion.wsaaMessageSender(properties);
        sender.afterPropertiesSet();
        client = new WsaaSoapClient(configuracion.wsaaWebServiceTemplate(marshaller, sender), properties);
    }

    @AfterEach
    void detener() throws Exception {
        sender.destroy();
        servidor.stop(0);
    }

    @Test
    void enviaElCmsAlEndpointDelAmbienteYDevuelveElXml() {
        respuesta = new Respuesta(200, "text/xml; charset=utf-8", """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/">
                  <soapenv:Body>
                    <loginCmsResponse xmlns="http://wsaa.view.sua.dvadac.desein.afip.gov">
                      <loginCmsReturn>&lt;loginTicketResponse/&gt;</loginCmsReturn>
                    </loginCmsResponse>
                  </soapenv:Body>
                </soapenv:Envelope>
                """);

        assertThat(client.loginCms(Ambiente.LIVE, "Q01TLWJhc2U2NA==")).isEqualTo("<loginTicketResponse/>");

        assertThat(rutaRecibida.get()).isEqualTo("/prod");
        assertThat(soapActionRecibida.get()).isEqualTo("\"\"");
        assertThat(cuerpoRecibido.get())
                .contains("http://wsaa.view.sua.dvadac.desein.afip.gov")
                .contains("in0>Q01TLWJhc2U2NA==</");
    }

    @ParameterizedTest
    @CsvSource({
            "coe.notAuthorized, SERVICIO_NO_AUTORIZADO",
            "coe.alreadyAuthenticated, TICKET_YA_EMITIDO",
            "cms.cert.expired, CREDENCIAL_INVALIDA",
            "cms.sign.invalid, CREDENCIAL_INVALIDA",
            "xml.generationTime.invalid, SOLICITUD_RECHAZADA",
            "wsn.notFound, SOLICITUD_RECHAZADA",
            "wsn.unavailable, AUTORIDAD_NO_DISPONIBLE",
            "wsaa.unavailable, AUTORIDAD_NO_DISPONIBLE",
            "wsaa.internalError, AUTORIDAD_NO_DISPONIBLE",
            "codigo.nuevo, SOLICITUD_RECHAZADA"
    })
    void traduceLosSoapFaults(String codigo, Motivo motivo) {
        respuesta = new Respuesta(500, "text/xml; charset=utf-8", """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/">
                  <soapenv:Body>
                    <soapenv:Fault>
                      <faultcode xmlns:ns1="http://xml.apache.org/axis/">ns1:%s</faultcode>
                      <faultstring>Detalle del error</faultstring>
                    </soapenv:Fault>
                  </soapenv:Body>
                </soapenv:Envelope>
                """.formatted(codigo));

        assertThatThrownBy(() -> client.loginCms(Ambiente.TEST, "cms"))
                .isInstanceOfSatisfying(AutenticacionAutoridadException.class, e -> {
                    assertThat(e.motivo()).isEqualTo(motivo);
                    assertThat(e.codigoAutoridad()).isEqualTo(codigo);
                })
                .hasMessageContaining("Detalle del error");
    }

    @Test
    void unaPaginaDeErrorDelProxyEsIndisponibilidad() {
        respuesta = new Respuesta(503, "text/html", "<html>Service Unavailable</html>");

        assertFalla(Motivo.AUTORIDAD_NO_DISPONIBLE);
    }

    @Test
    void unServidorApagadoEsIndisponibilidad() {
        servidor.stop(0);

        assertFalla(Motivo.AUTORIDAD_NO_DISPONIBLE);
    }

    @Test
    void unTimeoutDeLecturaEsIndisponibilidad() {
        respuesta = new Respuesta(-1, null, null);

        assertFalla(Motivo.AUTORIDAD_NO_DISPONIBLE);
    }

    @Test
    void unXmlInesperadoEsRespuestaInvalida() {
        respuesta = new Respuesta(200, "text/xml", """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/">
                  <soapenv:Body><otro xmlns="urn:x"/></soapenv:Body>
                </soapenv:Envelope>
                """);

        assertFalla(Motivo.RESPUESTA_INVALIDA);
    }

    private void assertFalla(Motivo motivo) {
        assertThatThrownBy(() -> client.loginCms(Ambiente.TEST, "cms"))
                .isInstanceOfSatisfying(AutenticacionAutoridadException.class,
                        e -> assertThat(e.motivo()).isEqualTo(motivo));
    }

    private void responder(HttpExchange intercambio) throws IOException {
        rutaRecibida.set(intercambio.getRequestURI().getPath());
        soapActionRecibida.set(intercambio.getRequestHeaders().getFirst("SOAPAction"));
        cuerpoRecibido.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        if (respuesta.status() < 0) {
            try {
                Thread.sleep(1_500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            intercambio.close();
            return;
        }
        byte[] cuerpo = respuesta.cuerpo().getBytes(StandardCharsets.UTF_8);
        intercambio.getResponseHeaders().set("Content-Type", respuesta.contentType());
        intercambio.sendResponseHeaders(respuesta.status(), cuerpo.length);
        intercambio.getResponseBody().write(cuerpo);
        intercambio.close();
    }
}
