package com.invoicing.infrastructure.authority.wsaa;

import com.invoicing.domain.certificate.AuthorityService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/** Builds the LoginTicketRequest.xml that is then signed to form the TRA. */
@Component
public class LoginTicketRequestBuilder {

    private static final ZoneId ARGENTINA_ZONE = ZoneId.of("America/Argentina/Buenos_Aires");

    private final Clock clock;
    private final Duration clockTolerance;

    public LoginTicketRequestBuilder(Clock clock, WsaaProperties properties) {
        this.clock = clock;
        this.clockTolerance = properties.traClockTolerance();
    }

    public String build(AuthorityService service) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        // source and destination are optional: the manual recommends omitting them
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
                now.getEpochSecond(),
                format(now.minus(clockTolerance)),
                format(now.plus(clockTolerance)),
                service.code());
    }

    private String format(Instant instant) {
        return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(instant.atZone(ARGENTINA_ZONE));
    }
}
