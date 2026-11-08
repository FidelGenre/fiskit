package com.facturacion.infrastructure.autoridad.wsaa;

import static com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo.RESPUESTA_INVALIDA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.domain.certificado.TicketAcceso;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LoginTicketResponseParserTest {

    private final LoginTicketResponseParser parser = new LoginTicketResponseParser();

    @Test
    void extraeTokenSignYFechasConElFormatoDelManual() {
        TicketAcceso ticket = parser.parsear("""
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <loginTicketResponse version="1.0">
                  <header>
                    <source>CN=wsaahomo, O=Autoridad, C=AR</source>
                    <destination>SERIALNUMBER=CUIT 20111111112, CN=prueba</destination>
                    <uniqueId>3866895167</uniqueId>
                    <generationTime>2019-09-26T13:56:14.467-03:00</generationTime>
                    <expirationTime>2019-09-27T01:56:14.467-03:00</expirationTime>
                  </header>
                  <credentials>
                    <token>TOKEN+base64==</token>
                    <sign>SIGN/base64==</sign>
                  </credentials>
                </loginTicketResponse>
                """.strip());

        assertThat(ticket.token()).isEqualTo("TOKEN+base64==");
        assertThat(ticket.sign()).isEqualTo("SIGN/base64==");
        assertThat(ticket.generadoEn()).isEqualTo(Instant.parse("2019-09-26T16:56:14.467Z"));
        assertThat(ticket.expiraEn()).isEqualTo(Instant.parse("2019-09-27T04:56:14.467Z"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "no es xml",
            "<otroDocumento/>",
            "<loginTicketResponse><credentials><token>t</token></credentials></loginTicketResponse>",
            "<loginTicketResponse><generationTime>ayer</generationTime><expirationTime>hoy</expirationTime>"
                    + "<token>t</token><sign>s</sign></loginTicketResponse>",
            "<loginTicketResponse><generationTime>2019-09-26T13:56:14-03:00</generationTime>"
                    + "<expirationTime>2019-09-27T01:56:14-03:00</expirationTime>"
                    + "<token></token><sign>s</sign></loginTicketResponse>"
    })
    void rechazaRespuestasInvalidas(String xml) {
        assertThatThrownBy(() -> parser.parsear(xml))
                .isInstanceOfSatisfying(AutenticacionAutoridadException.class,
                        e -> assertThat(e.motivo()).isEqualTo(RESPUESTA_INVALIDA));
    }

    @Test
    void noProcesaEntidadesExternas() {
        String xxe = """
                <!DOCTYPE loginTicketResponse [<!ENTITY xxe SYSTEM "file:///c:/windows/win.ini">]>
                <loginTicketResponse><token>&xxe;</token></loginTicketResponse>
                """;

        assertThatThrownBy(() -> parser.parsear(xxe))
                .isInstanceOfSatisfying(AutenticacionAutoridadException.class,
                        e -> assertThat(e.motivo()).isEqualTo(RESPUESTA_INVALIDA));
    }
}
