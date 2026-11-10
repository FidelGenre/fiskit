package com.invoicing.application.usecase;

import com.invoicing.domain.message.Message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ManageCredentialsUseCase.CredentialSummary;
import com.invoicing.application.port.in.ManageCredentialsUseCase.RegisterCredentialCommand;
import com.invoicing.application.port.out.CredentialRepository;
import com.invoicing.application.port.out.CertificateRequestRepository;
import com.invoicing.application.port.out.CertificateValidatorPort;
import com.invoicing.application.port.out.CertificateValidatorPort.CertificateInfo;
import com.invoicing.domain.certificate.Environment;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ManageCredentialsServiceTest {

    private static final DashboardSession SESSION = new DashboardSession(UUID.randomUUID(), UUID.randomUUID());
    private static final byte[] PEM = "pem".getBytes();

    private final CertificateValidatorPort validator = mock(CertificateValidatorPort.class);
    private final CredentialRepository repository = mock(CredentialRepository.class);
    private final CertificateRequestRepository requests = mock(CertificateRequestRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-08T12:00:00Z"), ZoneOffset.UTC);
    private final ManageCredentialsService service =
            new ManageCredentialsService(validator, repository, requests, clock);

    @Test
    void registersWhenTheCuitMatchesTheCertificate() {
        CertificateInfo info = info(20111111112L);
        when(validator.validate(PEM, PEM)).thenReturn(info);
        CredentialSummary summary = new CredentialSummary(UUID.randomUUID(), Environment.TEST, 20111111112L,
                Instant.EPOCH, Instant.EPOCH, "ACTIVE", Instant.EPOCH, false);
        when(repository.register(SESSION.tenantId(), Environment.TEST, 20111111112L, PEM, PEM, info)).thenReturn(summary);

        assertThat(service.register(SESSION, command("20-11111111-2"))).isEqualTo(summary);
    }

    @Test
    void rejectsACuitWithInvalidCheckDigitWithoutReadingFiles() {
        assertField(() -> service.register(SESSION, command("20111111113")), "cuit");
        verifyNoInteractions(validator, repository);
    }

    @Test
    void rejectsACertificateForAnotherCuit() {
        when(validator.validate(PEM, PEM)).thenReturn(info(33693450239L));

        assertField(() -> service.register(SESSION, command("20111111112")), "cuit");
        verify(repository, org.mockito.Mockito.never()).register(any(), any(), anyLong(), any(), any(), any());
    }

    @Test
    void rejectsACertificateWithoutCuit() {
        when(validator.validate(PEM, PEM)).thenReturn(info(null));

        assertField(() -> service.register(SESSION, command("20111111112")), "certificate");
    }

    @Test
    void rejectsEmptyOrLargeFiles() {
        assertField(() -> service.register(SESSION,
                new RegisterCredentialCommand(Environment.TEST, "20111111112", new byte[0], PEM)), "certificate");
        assertField(() -> service.register(SESSION,
                new RegisterCredentialCommand(Environment.TEST, "20111111112", PEM, new byte[70_000])), "private_key");
        verify(validator, org.mockito.Mockito.never()).validate(any(), eq(PEM));
    }

    @Test
    void withoutKeyUsesTheGeneratedRequestAndDeletesIt() {
        byte[] generated = "generated".getBytes();
        when(requests.pendingKey(SESSION.tenantId(), Environment.TEST, 20111111112L, clock.instant()))
                .thenReturn(Optional.of(generated));
        CertificateInfo info = info(20111111112L);
        when(validator.validate(PEM, generated)).thenReturn(info);

        service.register(SESSION, new RegisterCredentialCommand(Environment.TEST, "20111111112", PEM, null));

        verify(repository).register(SESSION.tenantId(), Environment.TEST, 20111111112L, PEM, generated, info);
        verify(requests).delete(SESSION.tenantId(), Environment.TEST, 20111111112L);
    }

    @Test
    void withoutKeyOrGeneratedRequestAsksForTheKey() {
        when(requests.pendingKey(any(), any(), anyLong(), any())).thenReturn(Optional.empty());

        assertField(() -> service.register(SESSION,
                new RegisterCredentialCommand(Environment.TEST, "20111111112", PEM, new byte[0])), "private_key");
        verifyNoInteractions(validator);
    }

    @Test
    void certificateFromAnotherRequestIsReportedOnTheCertificate() {
        byte[] generated = "generated".getBytes();
        when(requests.pendingKey(any(), any(), anyLong(), any())).thenReturn(Optional.of(generated));
        when(validator.validate(PEM, generated))
                .thenThrow(new InvalidDataException("private_key", Message.of("pem.key.mismatch")));

        assertField(() -> service.register(SESSION,
                new RegisterCredentialCommand(Environment.TEST, "20111111112", PEM, null)), "certificate");
        verify(requests, org.mockito.Mockito.never()).delete(any(), any(), anyLong());
    }

    private static RegisterCredentialCommand command(String cuit) {
        return new RegisterCredentialCommand(Environment.TEST, cuit, PEM, PEM);
    }

    private static CertificateInfo info(Long cuit) {
        return new CertificateInfo(cuit, Instant.EPOCH, Instant.EPOCH.plusSeconds(1), new byte[32]);
    }

    private static void assertField(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String field) {
        assertThatThrownBy(call).isInstanceOfSatisfying(InvalidDataException.class,
                e -> assertThat(e.field()).isEqualTo(field));
    }
}
