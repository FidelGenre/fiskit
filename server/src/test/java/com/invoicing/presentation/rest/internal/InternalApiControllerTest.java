package com.invoicing.presentation.rest.internal;

import com.invoicing.domain.message.Message;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.AuthenticateApiKeyUseCase;
import com.invoicing.application.port.in.AuthenticateDashboardUseCase;
import com.invoicing.application.port.in.DashboardQueryUseCase;
import com.invoicing.application.port.in.DashboardQueryUseCase.DashboardSummary;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ManageApiKeysUseCase;
import com.invoicing.application.port.in.ManageApiKeysUseCase.CreatedApiKey;
import com.invoicing.application.port.in.ManageApiKeysUseCase.ApiKeySummary;
import com.invoicing.application.port.in.ManageCredentialsUseCase;
import com.invoicing.application.port.in.ManageCredentialsUseCase.CredentialSummary;
import com.invoicing.application.port.in.ManageCredentialsUseCase.RegisterCredentialCommand;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.presentation.rest.error.ApiErrors;
import com.invoicing.presentation.security.SecurityConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({CredentialsController.class, ApiKeysController.class, DashboardController.class})
@Import({SecurityConfiguration.class, ApiErrors.class})
class InternalApiControllerTest {

    private static final String TOKEN = "t".repeat(40);
    private static final DashboardSession SESSION = new DashboardSession(UUID.randomUUID(), UUID.randomUUID());
    private static final String SESSION_TOKEN = "ses_test";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthenticateDashboardUseCase authenticateDashboard;

    @MockitoBean
    private AuthenticateApiKeyUseCase authenticateApiKey;

    @MockitoBean
    private ManageCredentialsUseCase credentials;

    @MockitoBean
    private ManageApiKeysUseCase apiKeys;

    @MockitoBean
    private DashboardQueryUseCase dashboard;

    @MockitoBean
    private com.invoicing.application.port.in.RateLimitUseCase limit;

    @MockitoBean
    private com.invoicing.application.port.in.ManageAccountUseCase accounts;

    @MockitoBean
    private com.invoicing.application.port.in.PlatformAdminUseCase platform;

    @BeforeEach
    void prepare() {
        when(authenticateDashboard.isInternalTokenValid(any())).thenReturn(false);
        when(authenticateDashboard.isInternalTokenValid(TOKEN)).thenReturn(true);
        when(authenticateDashboard.session(any())).thenReturn(Optional.empty());
        when(authenticateDashboard.session(SESSION_TOKEN)).thenReturn(Optional.of(SESSION));
    }

    @Test
    void withoutInternalTokenReturns401() throws Exception {
        mvc.perform(get("/internal/api-keys"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("internal_auth_invalid"));
    }

    @Test
    void internalTokenWithoutValidSessionReturns401() throws Exception {
        mvc.perform(get("/internal/api-keys").header("X-Internal-Token", TOKEN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("session_invalid"));
        mvc.perform(get("/internal/api-keys").header("X-Internal-Token", TOKEN).header("X-Session-Token", "ses_other"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("session_invalid"));
    }

    @Test
    void tenantIsNeverTakenFromAHeader() throws Exception {
        // The header the previous version used no longer authenticates anything
        mvc.perform(get("/internal/api-keys").header("X-Internal-Token", TOKEN)
                        .header("X-Tenant-Id", SESSION.tenantId().toString()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("session_invalid"));
    }

    @Test
    void publicApiKeyCannotOpenTheInternalApi() throws Exception {
        when(authenticateApiKey.authenticate(anyString())).thenReturn(Optional.of(
                new com.invoicing.application.command.TenantContext(SESSION.tenantId(), Environment.LIVE)));

        mvc.perform(get("/internal/api-keys").header("Authorization", "Bearer sk_live_" + "a".repeat(32)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void uploadsTheCertificateAsMultipart() throws Exception {
        UUID id = UUID.randomUUID();
        when(credentials.register(eq(SESSION), any())).thenReturn(new CredentialSummary(id, Environment.TEST,
                20111111112L, Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2028-01-01T00:00:00Z"),
                "ACTIVE", Instant.parse("2026-11-07T00:00:00Z"), false));

        mvc.perform(authenticated(multipart("/internal/credentials")
                        .file(new MockMultipartFile("certificate", "cert.crt", "application/x-x509-ca-cert", "CRT".getBytes()))
                        .file(new MockMultipartFile("private_key", "private.key", "application/octet-stream", "KEY".getBytes()))
                        .param("environment", "test")
                        .param("cuit", "20-11111111-2")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.environment").value("test"))
                .andExpect(jsonPath("$.cuit").value("20111111112"))
                .andExpect(jsonPath("$.valid_until").value("2028-01-01T00:00:00Z"))
                .andExpect(jsonPath("$.status").value("active"));

        ArgumentCaptor<RegisterCredentialCommand> command = ArgumentCaptor.forClass(RegisterCredentialCommand.class);
        verify(credentials).register(eq(SESSION), command.capture());
        assertThat(command.getValue().environment()).isEqualTo(Environment.TEST);
        assertThat(command.getValue().cuit()).isEqualTo("20-11111111-2");
        assertThat(new String(command.getValue().certificatePem())).isEqualTo("CRT");
        assertThat(new String(command.getValue().privateKeyPem())).isEqualTo("KEY");
    }

    @Test
    void missingFileOrInvalidDataReturns400WithTheField() throws Exception {
        mvc.perform(authenticated(multipart("/internal/credentials")
                        .file(new MockMultipartFile("private_key", "private.key", null, "KEY".getBytes()))
                        .param("environment", "test").param("cuit", "20111111112")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("parameter_missing"))
                .andExpect(jsonPath("$.error.param").value("certificate"));

        when(credentials.register(any(), any())).thenThrow(new InvalidDataException("cuit", Message.of("cuit.invalid")));
        mvc.perform(authenticated(multipart("/internal/credentials")
                        .file(new MockMultipartFile("certificate", "c", null, "C".getBytes()))
                        .file(new MockMultipartFile("private_key", "k", null, "K".getBytes()))
                        .param("environment", "test").param("cuit", "20111111112")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("cuit"))
                .andExpect(jsonPath("$.error.message").value("The CUIT is not valid"));

        // The dashboard sends the language of the screen: its errors come back in that language
        mvc.perform(authenticated(multipart("/internal/credentials")
                        .file(new MockMultipartFile("certificate", "c", null, "C".getBytes()))
                        .file(new MockMultipartFile("private_key", "k", null, "K".getBytes()))
                        .param("environment", "test").param("cuit", "20111111112")
                        .header("Accept-Language", "es")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("El CUIT no es válido"))
                .andExpect(header().string("Content-Language", "es"));
    }

    @Test
    void createsAnApiKeyAndReturnsTheSecretOnlyOnce() throws Exception {
        ApiKeySummary summary = new ApiKeySummary(UUID.randomUUID(), "Test key", Environment.TEST, "sk_test_AbCd",
                Instant.parse("2026-11-07T00:00:00Z"), null, null);
        when(apiKeys.create(SESSION, Environment.TEST, null)).thenReturn(new CreatedApiKey(summary, "sk_test_secret"));
        when(apiKeys.list(SESSION)).thenReturn(List.of(summary));

        mvc.perform(authenticated(post("/internal/api-keys")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"environment\": \"test\"}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.secret").value("sk_test_secret"))
                .andExpect(jsonPath("$.prefix").value("sk_test_AbCd"));

        mvc.perform(authenticated(get("/internal/api-keys")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].prefix").value("sk_test_AbCd"))
                .andExpect(jsonPath("$[0].secret").doesNotExist());
    }

    @Test
    void invalidEnvironmentReturns400() throws Exception {
        mvc.perform(authenticated(get("/internal/dashboard/summary").param("environment", "prod")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("environment"));
    }

    @Test
    void returnsTheDashboardSummary() throws Exception {
        when(dashboard.summary(SESSION, Environment.LIVE)).thenReturn(new DashboardSummary(Environment.LIVE,
                Instant.parse("2026-11-01T03:00:00Z"), 9, 3, 1, 2, 0.9, 0.5, com.invoicing.domain.billing.Plan.STARTER, 500));

        mvc.perform(authenticated(get("/internal/dashboard/summary")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.environment").value("live"))
                .andExpect(jsonPath("$.invoices_authorized").value(9))
                .andExpect(jsonPath("$.success_rate").value(0.9))
                .andExpect(jsonPath("$.monthly_quota").value(500))
                .andExpect(jsonPath("$.plan").value("starter"));
    }

    private <T extends org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<?>> T authenticated(T payload) {
        payload.header("X-Internal-Token", TOKEN).header("X-Session-Token", SESSION_TOKEN);
        return payload;
    }
}
