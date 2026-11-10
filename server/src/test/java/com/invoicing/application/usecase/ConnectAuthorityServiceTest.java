package com.invoicing.application.usecase;

import com.invoicing.domain.message.Message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.ConnectAuthorityUseCase.StepStatus;
import com.invoicing.application.port.in.ConnectAuthorityUseCase.GenerateRequestCommand;
import com.invoicing.application.port.in.ConnectAuthorityUseCase.ConnectionStep;
import com.invoicing.application.port.in.ConnectAuthorityUseCase.ConnectionResult;
import com.invoicing.application.port.in.ConnectAuthorityUseCase.CertificateRequest;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.application.port.out.AuthoritySettingsRepository;
import com.invoicing.application.port.out.CredentialNotConfiguredException;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.CredentialRepository;
import com.invoicing.application.port.out.AuthorityInvoicingException;
import com.invoicing.application.port.out.AuthorityInvoicingPort;
import com.invoicing.application.port.out.AuthorityInvoicingPort.AuthorityPointOfSale;
import com.invoicing.application.port.out.CertificateRequestGeneratorPort;
import com.invoicing.application.port.out.CertificateRequestGeneratorPort.GeneratedRequest;
import com.invoicing.application.port.out.CertificateRequestRepository;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AuthorityService;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.invoice.AuthorityMessage;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConnectAuthorityServiceTest {

    private static final DashboardSession SESSION = new DashboardSession(UUID.randomUUID(), UUID.randomUUID());
    private static final Instant NOW = Instant.parse("2026-11-08T12:00:00Z");
    private static final DecryptedCredential CREDENTIAL = new DecryptedCredential(
            UUID.randomUUID(), SESSION.tenantId(), Environment.TEST, 20111111112L, new byte[0], new byte[0], new byte[32]);
    private static final AccessTicket TICKET = new AccessTicket("t", "s", NOW, NOW.plusSeconds(3600));

    private final CertificateRequestGeneratorPort generator = mock(CertificateRequestGeneratorPort.class);
    private final CertificateRequestRepository requests = mock(CertificateRequestRepository.class);
    private final AuthoritySettingsRepository settings = mock(AuthoritySettingsRepository.class);
    private final CredentialPort credentials = mock(CredentialPort.class);
    private final CredentialRepository summaries = mock(CredentialRepository.class);
    private final AuthorityAuthenticationPort authentication = mock(AuthorityAuthenticationPort.class);
    private final AuthorityInvoicingPort invoicing = mock(AuthorityInvoicingPort.class);
    private final ConnectAuthorityService service = new ConnectAuthorityService(generator, requests,
            settings, credentials, summaries, authentication, invoicing, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void generatesTheRequestAndStoresTheKeyWithExpiry() {
        byte[] key = "key".getBytes();
        when(generator.generate(20111111112L, "My Company Inc", "fiskit"))
                .thenReturn(new GeneratedRequest("CSR".getBytes(), key));

        CertificateRequest request = service.generateRequest(SESSION,
                new GenerateRequestCommand(Environment.LIVE, "20-11111111-2", "  My Company Inc ", "fiskit"));

        assertThat(request.csrPem()).isEqualTo("CSR");
        assertThat(request.fileName()).isEqualTo("fiskit-20111111112.csr");
        verify(requests).save(SESSION.tenantId(), Environment.LIVE, 20111111112L, "fiskit", key,
                NOW.plus(ConnectAuthorityService.REQUEST_VALIDITY));
    }

    @Test
    void rejectsInvalidDataBeforeGeneratingKeys() {
        assertField(new GenerateRequestCommand(Environment.TEST, "20111111113", "Company", "alias"), "cuit");
        assertField(new GenerateRequestCommand(Environment.TEST, "20111111112", "  ", "alias"), "company_name");
        assertField(new GenerateRequestCommand(Environment.TEST, "20111111112", "Company", "con espacio"), "alias");
        assertField(new GenerateRequestCommand(null, "20111111112", "Company", "alias"), "environment");
        verifyNoInteractions(generator, requests);
    }

    @Test
    void withoutCertificateTheFirstStepFailsAndTheRestAreSkipped() {
        when(credentials.getActive(SESSION.tenantId(), Environment.TEST))
                .thenThrow(new CredentialNotConfiguredException(Environment.TEST));

        ConnectionResult result = service.testConnection(SESSION, Environment.TEST);

        assertThat(result.successful()).isFalse();
        assertThat(result.steps()).extracting(ConnectionStep::status)
                .containsExactly(StepStatus.ERROR, StepStatus.SKIPPED, StepStatus.SKIPPED);
        verifyNoInteractions(authentication, invoicing);
    }

    @Test
    void unauthorizedServiceExplainsWhereToAuthorizeIt() {
        when(credentials.getActive(SESSION.tenantId(), Environment.LIVE)).thenReturn(CREDENTIAL);
        when(authentication.getTicketAfterFix(CREDENTIAL, AuthorityService.WSFE)).thenThrow(new AuthorityAuthenticationException(
                AuthorityAuthenticationException.Reason.SERVICE_NOT_AUTHORIZED, "coe.notAuthorized", Message.of("authority.serviceNotAuthorized"), null));

        ConnectionResult result = service.testConnection(SESSION, Environment.LIVE);

        ConnectionStep step = result.steps().get(1);
        assertThat(step.status()).isEqualTo(StepStatus.ERROR);
        assertThat(step.detail().english()).contains("Administrador de Relaciones");
        assertThat(step.authorityCode()).isEqualTo("coe.notAuthorized");
        assertThat(result.steps().get(2).status()).isEqualTo(StepStatus.SKIPPED);
    }

    @Test
    void inTestingWithoutPointsOfSaleTheConnectionSucceeds() {
        withTicket(Environment.TEST);
        when(invoicing.pointsOfSale(TICKET, CREDENTIAL)).thenReturn(List.of());

        ConnectionResult result = service.testConnection(SESSION, Environment.TEST);

        assertThat(result.successful()).isTrue();
        assertThat(result.steps()).extracting(ConnectionStep::status).containsOnly(StepStatus.OK);
    }

    @Test
    void inProductionAnEnabledPointOfSaleIsRequired() {
        withTicket(Environment.LIVE);
        AuthorityPointOfSale blocked = new AuthorityPointOfSale(2, "CAE", true, null);
        when(invoicing.pointsOfSale(TICKET, CREDENTIAL)).thenReturn(List.of(blocked));

        ConnectionResult result = service.testConnection(SESSION, Environment.LIVE);

        assertThat(result.successful()).isFalse();
        assertThat(result.steps().get(2).status()).isEqualTo(StepStatus.ERROR);
        assertThat(result.pointsOfSale()).containsExactly(blocked);

        when(invoicing.pointsOfSale(TICKET, CREDENTIAL))
                .thenReturn(List.of(blocked, new AuthorityPointOfSale(3, "CAE", false, null)));
        assertThat(service.testConnection(SESSION, Environment.LIVE).successful()).isTrue();
    }

    @Test
    void unrepresentedCuitIsExplained() {
        withTicket(Environment.LIVE);
        when(invoicing.pointsOfSale(TICKET, CREDENTIAL)).thenThrow(new AuthorityInvoicingException(
                AuthorityInvoicingException.Reason.AUTHENTICATION_REJECTED,
                List.of(new AuthorityMessage(600, "CUIT not found")), Message.of("wsfe.authRejected", "FEParamGetPtosVenta"), null));

        ConnectionResult result = service.testConnection(SESSION, Environment.LIVE);

        assertThat(result.successful()).isFalse();
        assertThat(result.steps().get(2).detail().english()).contains("20111111112").contains("delegate");
        assertThat(result.steps().get(2).authorityCode()).isEqualTo("600");
    }

    @Test
    void validatesTheDefaultPointOfSale() {
        assertThatThrownBy(() -> service.saveDefaultPointOfSale(SESSION, Environment.TEST, 100_000))
                .isInstanceOfSatisfying(InvalidDataException.class,
                        e -> assertThat(e.field()).isEqualTo("default_point_of_sale"));

        service.saveDefaultPointOfSale(SESSION, Environment.TEST, 3);
        service.saveDefaultPointOfSale(SESSION, Environment.LIVE, null);
        verify(settings).saveDefaultPointOfSale(SESSION.tenantId(), Environment.TEST, 3);
        verify(settings).saveDefaultPointOfSale(SESSION.tenantId(), Environment.LIVE, null);
    }

    private void withTicket(Environment environment) {
        when(credentials.getActive(SESSION.tenantId(), environment)).thenReturn(CREDENTIAL);
        when(authentication.getTicketAfterFix(CREDENTIAL, AuthorityService.WSFE)).thenReturn(TICKET);
        when(summaries.list(SESSION.tenantId())).thenReturn(List.of());
    }

    private void assertField(GenerateRequestCommand command, String field) {
        assertThatThrownBy(() -> service.generateRequest(SESSION, command))
                .isInstanceOfSatisfying(InvalidDataException.class, e -> assertThat(e.field()).isEqualTo(field));
        verify(generator, org.mockito.Mockito.never()).generate(anyLong(), anyString(), anyString());
        verify(requests, org.mockito.Mockito.never()).save(any(), any(), anyLong(), any(), any(), any());
    }
}
