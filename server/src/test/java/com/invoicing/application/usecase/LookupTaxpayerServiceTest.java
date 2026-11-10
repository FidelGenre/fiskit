package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.TaxpayerLookupUnavailableException;
import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.TaxpayerRegistryPort;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.certificate.AuthorityService;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.Taxpayer;
import com.invoicing.domain.message.Message;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LookupTaxpayerServiceTest {

    private static final DecryptedCredential PLATFORM = new DecryptedCredential(UUID.randomUUID(), UUID.randomUUID(),
            Environment.LIVE, 20123456786L, new byte[0], new byte[0], new byte[32]);
    private static final AccessTicket TICKET = new AccessTicket("T", "S", Instant.now(), Instant.now().plus(Duration.ofHours(12)));
    private static final Taxpayer ACME = new Taxpayer(30712345671L, "ACME SA", true, true,
            Taxpayer.VatCondition.REGISTERED, null, null);

    private final CredentialPort credentials = mock(CredentialPort.class);
    private final AuthorityAuthenticationPort authentication = mock(AuthorityAuthenticationPort.class);
    private final TaxpayerRegistryPort registry = mock(TaxpayerRegistryPort.class);
    private final MutableClock clock = new MutableClock();
    private LookupTaxpayerService service;

    @BeforeEach
    void prepare() {
        service = new LookupTaxpayerService(credentials, authentication, registry, clock);
        when(credentials.platformCredential(Environment.LIVE)).thenReturn(Optional.of(PLATFORM));
        when(authentication.getTicket(PLATFORM, AuthorityService.TAXPAYER_REGISTRY)).thenReturn(TICKET);
    }

    @Test
    void looksUpWithThePlatformCredentialAndKeepsTheAnswerForADay() {
        when(registry.find(TICKET, PLATFORM, 30712345671L)).thenReturn(Optional.of(ACME));

        assertThat(service.find(30712345671L)).contains(ACME);
        assertThat(service.find(30712345671L)).contains(ACME);
        verify(registry, times(1)).find(any(), any(), anyLong());

        clock.now = clock.now.plus(Duration.ofHours(25));
        assertThat(service.find(30712345671L)).contains(ACME);
        verify(registry, times(2)).find(any(), any(), anyLong());
    }

    @Test
    void anInvalidCuitIsRejectedWithoutQueryingTheRegistry() {
        assertThatThrownBy(() -> service.find(30712345670L)).isInstanceOf(InvalidDataException.class);
        verify(registry, times(0)).find(any(), any(), anyLong());
    }

    @Test
    void withoutAuthorizationOrPlatformCredentialTheLookupIsUnavailable() {
        when(authentication.getTicket(eq(PLATFORM), eq(AuthorityService.TAXPAYER_REGISTRY))).thenThrow(
                new AuthorityAuthenticationException(AuthorityAuthenticationException.Reason.SERVICE_NOT_AUTHORIZED,
                        Message.of("authority.serviceNotAuthorized")));
        assertThatThrownBy(() -> service.find(30712345671L)).isInstanceOf(TaxpayerLookupUnavailableException.class);

        when(credentials.platformCredential(Environment.LIVE)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.find(30712345671L)).isInstanceOf(TaxpayerLookupUnavailableException.class);
    }

    private static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-11-10T12:00:00Z");

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
