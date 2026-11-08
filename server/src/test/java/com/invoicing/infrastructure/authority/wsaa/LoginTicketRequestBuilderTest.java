package com.invoicing.infrastructure.authority.wsaa;

import static org.assertj.core.api.Assertions.assertThat;

import com.invoicing.domain.certificate.AuthorityService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class LoginTicketRequestBuilderTest {

    @Test
    void generatesTheXmlWithArgentinaTimeAndClockTolerance() {
        Instant now = Instant.parse("2026-11-07T15:00:00.750Z");
        var builder = new LoginTicketRequestBuilder(
                Clock.fixed(now, ZoneOffset.UTC), WsaaTestProperties.withAlgorithm("SHA256withRSA"));

        String xml = builder.build(AuthorityService.WSFE);

        assertThat(xml)
                .startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
                .contains("<uniqueId>" + now.getEpochSecond() + "</uniqueId>")
                .contains("<generationTime>2026-11-07T11:50:00-03:00</generationTime>")
                .contains("<expirationTime>2026-11-07T12:10:00-03:00</expirationTime>")
                .contains("<service>wsfe</service>")
                .doesNotContain("<source>", "<destination>");
    }
}
