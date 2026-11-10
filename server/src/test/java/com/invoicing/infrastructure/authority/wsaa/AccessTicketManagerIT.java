package com.invoicing.infrastructure.authority.wsaa;

import com.invoicing.domain.message.Message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.AuthorityAuthenticationException.Reason;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AuthorityService;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.support.TestCredentials;
import com.invoicing.support.PostgresIntegrationTest;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class AccessTicketManagerIT extends PostgresIntegrationTest {

    private static final TestCredentials CERTIFICATE = TestCredentials.valid();
    private static final Instant START = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    @Autowired
    private AccessTicketManager manager;

    @MockitoBean
    private WsaaSoapClient client;

    @MockitoBean
    private Clock clock;

    private DecryptedCredential credential;

    @BeforeEach
    void prepareCredential() throws SQLException {
        clockAt(START);
        UUID tenantId = UUID.randomUUID();
        UUID credentialId = UUID.randomUUID();
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO tenants (id, legal_name, contact_email) VALUES ('%s', 'T', 't@t')"
                    .formatted(tenantId));
            statement.execute("""
                    INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                        certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id, certificate_sha256,
                        valid_from, valid_until)
                    VALUES ('%s', '%s', 'TEST', '\\x00', '\\x01', '\\x00', '\\x00', '\\x00', 'k', '\\x00',
                        now(), now() + interval '1 year')
                    """.formatted(credentialId, tenantId));
        }
        credential = new DecryptedCredential(credentialId, tenantId, Environment.TEST, 20111111112L,
                CERTIFICATE.certificatePem(), CERTIFICATE.pkcs8KeyPem(), new byte[32]);
    }

    @Test
    void requestsTheTicketOnceAndReusesItWhileValid() throws Exception {
        authorityIssues("SECRET-TOKEN", "SECRET-SIGN", START);

        AccessTicket first = get();
        clockAt(START.plus(Duration.ofHours(11)));
        AccessTicket second = get();

        assertThat(first.token()).isEqualTo("SECRET-TOKEN");
        assertThat(second.sign()).isEqualTo("SECRET-SIGN");
        assertThat(second.expiresAt()).isEqualTo(first.expiresAt());
        verify(client, times(1)).loginCms(any(), anyString());
    }

    @Test
    void storesTokenAndSignEncrypted() throws Exception {
        authorityIssues("SECRET-TOKEN", "SECRET-SIGN", START);

        get();

        try (Connection connection = adminConnection();
                PreparedStatement query = connection.prepareStatement(
                        "SELECT token_ciphertext, sign_ciphertext FROM access_tickets WHERE credential_id = ?")) {
            query.setObject(1, credential.id());
            try (ResultSet row = query.executeQuery()) {
                assertThat(row.next()).isTrue();
                assertThat(new String(row.getBytes(1), StandardCharsets.ISO_8859_1)).doesNotContain("SECRET-TOKEN");
                assertThat(new String(row.getBytes(2), StandardCharsets.ISO_8859_1)).doesNotContain("SECRET-SIGN");
            }
        }
    }

    @Test
    void renewsWhenTheTicketExpired() {
        authorityIssues("OLD", "S", START);
        get();

        Instant after = START.plus(Duration.ofHours(12)).plusSeconds(1);
        clockAt(after);
        authorityIssues("NEW", "S", after);

        assertThat(get().token()).isEqualTo("NEW");
        verify(client, times(2)).loginCms(any(), anyString());
    }

    @Test
    void concurrentRequestsMakeASingleAuthorityCall() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        when(client.loginCms(any(), anyString())).thenAnswer(invocation -> {
            Thread.sleep(400);
            return authorityResponse("UNICO", "S", START);
        });

        List<Future<AccessTicket>> results = new ArrayList<>();
        try (ExecutorService threads = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                results.add(threads.submit(() -> {
                    start.await();
                    return get();
                }));
            }
            start.countDown();
            for (Future<AccessTicket> result : results) {
                assertThat(result.get().token()).isEqualTo("UNICO");
            }
        }
        verify(client, times(1)).loginCms(any(), anyString());
    }

    @Test
    void afterATransientErrorWaits60Seconds() {
        when(client.loginCms(any(), anyString())).thenThrow(new AuthorityAuthenticationException(
                Reason.AUTHORITY_UNAVAILABLE, "wsaa.unavailable", Message.of("wsaa.unreachable"), null));

        assertFails(Reason.AUTHORITY_UNAVAILABLE, "wsaa.unavailable");
        clockAt(START.plusSeconds(59));
        assertFails(Reason.AUTHORITY_UNAVAILABLE, "wsaa.unavailable");
        verify(client, times(1)).loginCms(any(), anyString());

        clockAt(START.plusSeconds(61));
        reset(client);
        authorityIssues("RECOVERED", "S", START.plusSeconds(61));

        assertThat(get().token()).isEqualTo("RECOVERED");
    }

    @Test
    void afterAPermanentErrorDoesNotRetryEvenWithMoreRequests() {
        when(client.loginCms(any(), anyString())).thenThrow(new AuthorityAuthenticationException(
                Reason.INVALID_CREDENTIAL, "cms.cert.untrusted", Message.of("pem.certificate.invalid"), null));

        assertFails(Reason.INVALID_CREDENTIAL, "cms.cert.untrusted");
        clockAt(START.plus(Duration.ofMinutes(14)));
        assertFails(Reason.INVALID_CREDENTIAL, "cms.cert.untrusted");

        verify(client, times(1)).loginCms(any(), anyString());
    }

    @Test
    void afterAFixAPermanentErrorIsCheckedAgainButNotBeforeTheMinimumWait() {
        when(client.loginCms(any(), anyString())).thenThrow(new AuthorityAuthenticationException(
                Reason.INVALID_CREDENTIAL, "coe.notAuthorized", Message.of("pem.certificate.invalid"), null));
        assertFails(Reason.INVALID_CREDENTIAL, "coe.notAuthorized");

        clockAt(START.plusSeconds(30));
        assertThatThrownBy(() -> manager.getTicketAfterFix(credential, AuthorityService.WSFE))
                .isInstanceOf(AuthorityAuthenticationException.class);
        verify(client, times(1)).loginCms(any(), anyString());

        clockAt(START.plusSeconds(61));
        reset(client);
        authorityIssues("AUTHORIZED", "S", START.plusSeconds(61));

        assertThat(manager.getTicketAfterFix(credential, AuthorityService.WSFE).token()).isEqualTo("AUTHORIZED");
    }

    @Test
    void afterAFixATransientErrorStillWaits() {
        when(client.loginCms(any(), anyString())).thenThrow(new AuthorityAuthenticationException(
                Reason.AUTHORITY_UNAVAILABLE, "wsaa.unavailable", Message.of("wsaa.unreachable"), null));
        assertFails(Reason.AUTHORITY_UNAVAILABLE, "wsaa.unavailable");

        clockAt(START.plusSeconds(30));
        assertThatThrownBy(() -> manager.getTicketAfterFix(credential, AuthorityService.WSFE))
                .isInstanceOf(AuthorityAuthenticationException.class);
        verify(client, times(1)).loginCms(any(), anyString());
    }

    @Test
    void ifTheAuthorityAlreadyIssuedATicketWeDoNotHaveReportsTheReason() {
        when(client.loginCms(any(), anyString())).thenThrow(new AuthorityAuthenticationException(
                Reason.TICKET_ALREADY_ISSUED, "coe.alreadyAuthenticated", Message.of("wsaa.rejected", "Already has a TA"), null));

        assertFails(Reason.TICKET_ALREADY_ISSUED, "coe.alreadyAuthenticated");
    }

    @Test
    void withinTheMarginUsesThePreviousTicketIfWsaaFails() {
        authorityIssues("PREVIOUS", "S", START);
        get();

        clockAt(START.plus(Duration.ofHours(12)).minusSeconds(30));
        when(client.loginCms(any(), anyString())).thenThrow(new AuthorityAuthenticationException(
                Reason.TICKET_ALREADY_ISSUED, "coe.alreadyAuthenticated", Message.of("wsaa.rejected", "Already has a TA"), null));

        assertThat(get().token()).isEqualTo("PREVIOUS");
        assertThat(get().token()).isEqualTo("PREVIOUS");
        verify(client, times(2)).loginCms(any(), anyString());
    }

    @Test
    void invalidCredentialNeverReachesTheAuthorityNorCausesBackoff() throws Exception {
        DecryptedCredential rota = new DecryptedCredential(credential.id(), credential.tenantId(),
                Environment.TEST, 20111111112L, "garbage".getBytes(StandardCharsets.UTF_8), credential.privateKeyPem(), credential.dek());

        assertThatThrownBy(() -> manager.getTicket(rota, AuthorityService.WSFE))
                .isInstanceOfSatisfying(AuthorityAuthenticationException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.INVALID_CREDENTIAL));

        verify(client, never()).loginCms(any(), anyString());
        authorityIssues("OK", "S", START);
        assertThat(get().token()).isEqualTo("OK");
    }

    private AccessTicket get() {
        return manager.getTicket(credential, AuthorityService.WSFE);
    }

    private void clockAt(Instant instant) {
        when(clock.instant()).thenReturn(instant);
    }

    private void authorityIssues(String token, String sign, Instant generated) {
        when(client.loginCms(any(), anyString())).thenReturn(authorityResponse(token, sign, generated));
    }

    private void assertFails(Reason reason, String code) {
        assertThatThrownBy(this::get).isInstanceOfSatisfying(AuthorityAuthenticationException.class, e -> {
            assertThat(e.reason()).isEqualTo(reason);
            assertThat(e.authorityCode()).isEqualTo(code);
        });
    }

    private static String authorityResponse(String token, String sign, Instant generated) {
        return """
                <loginTicketResponse version="1.0">
                  <header>
                    <generationTime>%s</generationTime>
                    <expirationTime>%s</expirationTime>
                  </header>
                  <credentials><token>%s</token><sign>%s</sign></credentials>
                </loginTicketResponse>
                """.formatted(generated, generated.plus(Duration.ofHours(12)), token, sign);
    }
}
