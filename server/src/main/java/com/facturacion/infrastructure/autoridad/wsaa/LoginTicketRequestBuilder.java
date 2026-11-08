package com.facturacion.infrastructure.autoridad.wsaa;

import com.facturacion.domain.certificado.ServicioAutoridad;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/** Arma el LoginTicketRequest.xml que después se firma para formar el TRA. */
@Component
public class LoginTicketRequestBuilder {

    private static final ZoneId ZONA_ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");

    private final Clock clock;
    private final Duration toleranciaReloj;

    public LoginTicketRequestBuilder(Clock clock, WsaaProperties properties) {
        this.clock = clock;
        this.toleranciaReloj = properties.traClockTolerance();
    }

    public String construir(ServicioAutoridad servicio) {
        Instant ahora = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        // source y destination son opcionales: el manual recomienda omitirlos
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <loginTicketRequest version="1.0">
                  <header>
                    <uniqueId>%d</uniqueId>
                    <generationTime>%s</generationTime>
                    <expirationTime>%s</expirationTime>
                  </header>
                  <service>%s</service>
                </loginTicketRequest>
                """.formatted(
                ahora.getEpochSecond(),
                formatear(ahora.minus(toleranciaReloj)),
                formatear(ahora.plus(toleranciaReloj)),
                servicio.codigo());
    }

    private String formatear(Instant instante) {
        return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(instante.atZone(ZONA_ARGENTINA));
    }
}
