package com.facturacion.presentation.rest.internal;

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

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.AutenticarApiKeyUseCase;
import com.facturacion.application.port.in.AutenticarPanelUseCase;
import com.facturacion.application.port.in.ConsultarPanelUseCase;
import com.facturacion.application.port.in.ConsultarPanelUseCase.ResumenPanel;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.in.GestionarApiKeysUseCase;
import com.facturacion.application.port.in.GestionarApiKeysUseCase.ApiKeyCreada;
import com.facturacion.application.port.in.GestionarApiKeysUseCase.ApiKeyResumen;
import com.facturacion.application.port.in.GestionarCredencialesUseCase;
import com.facturacion.application.port.in.GestionarCredencialesUseCase.CredencialResumen;
import com.facturacion.application.port.in.GestionarCredencialesUseCase.RegistrarCredencialCommand;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.presentation.rest.error.ApiErrors;
import com.facturacion.presentation.security.SecurityConfiguration;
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
    private static final SesionPanel SESION = new SesionPanel(UUID.randomUUID(), UUID.randomUUID());
    private static final String SESION_TOKEN = "ses_prueba";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AutenticarPanelUseCase autenticarPanel;

    @MockitoBean
    private AutenticarApiKeyUseCase autenticarApiKey;

    @MockitoBean
    private GestionarCredencialesUseCase credenciales;

    @MockitoBean
    private GestionarApiKeysUseCase apiKeys;

    @MockitoBean
    private ConsultarPanelUseCase panel;

    @MockitoBean
    private com.facturacion.application.port.in.LimitarUsoUseCase limitar;

    @MockitoBean
    private com.facturacion.application.port.in.GestionarCuentaUseCase cuentas;

    @MockitoBean
    private com.facturacion.application.port.in.AdministrarPlataformaUseCase plataforma;

    @BeforeEach
    void preparar() {
        when(autenticarPanel.tokenInternoValido(any())).thenReturn(false);
        when(autenticarPanel.tokenInternoValido(TOKEN)).thenReturn(true);
        when(autenticarPanel.sesion(any())).thenReturn(Optional.empty());
        when(autenticarPanel.sesion(SESION_TOKEN)).thenReturn(Optional.of(SESION));
    }

    @Test
    void sinTokenInternoResponde401() throws Exception {
        mvc.perform(get("/internal/api-keys"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("internal_auth_invalid"));
    }

    @Test
    void conTokenInternoPeroSinSesionValidaResponde401() throws Exception {
        mvc.perform(get("/internal/api-keys").header("X-Internal-Token", TOKEN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("session_invalid"));
        mvc.perform(get("/internal/api-keys").header("X-Internal-Token", TOKEN).header("X-Session-Token", "ses_otra"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("session_invalid"));
    }

    @Test
    void elTenantNuncaSeTomaDeUnHeader() throws Exception {
        // El header que usaba la versión anterior ya no autentica nada
        mvc.perform(get("/internal/api-keys").header("X-Internal-Token", TOKEN)
                        .header("X-Tenant-Id", SESION.tenantId().toString()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("session_invalid"));
    }

    @Test
    void unaApiKeyPublicaNoAbreLaApiInterna() throws Exception {
        when(autenticarApiKey.autenticar(anyString())).thenReturn(Optional.of(
                new com.facturacion.application.command.ContextoTenant(SESION.tenantId(), Ambiente.LIVE)));

        mvc.perform(get("/internal/api-keys").header("Authorization", "Bearer sk_live_" + "a".repeat(32)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void subeElCertificadoComoMultipart() throws Exception {
        UUID id = UUID.randomUUID();
        when(credenciales.registrar(eq(SESION), any())).thenReturn(new CredencialResumen(id, Ambiente.TEST,
                20111111112L, Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2028-01-01T00:00:00Z"),
                "ACTIVE", Instant.parse("2026-11-07T00:00:00Z")));

        mvc.perform(autenticado(multipart("/internal/credentials")
                        .file(new MockMultipartFile("certificate", "cert.crt", "application/x-x509-ca-cert", "CRT".getBytes()))
                        .file(new MockMultipartFile("private_key", "clave.key", "application/octet-stream", "KEY".getBytes()))
                        .param("environment", "test")
                        .param("cuit", "20-11111111-2")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.environment").value("test"))
                .andExpect(jsonPath("$.cuit").value("20111111112"))
                .andExpect(jsonPath("$.valid_until").value("2028-01-01T00:00:00Z"))
                .andExpect(jsonPath("$.status").value("active"));

        ArgumentCaptor<RegistrarCredencialCommand> comando = ArgumentCaptor.forClass(RegistrarCredencialCommand.class);
        verify(credenciales).registrar(eq(SESION), comando.capture());
        assertThat(comando.getValue().ambiente()).isEqualTo(Ambiente.TEST);
        assertThat(comando.getValue().cuit()).isEqualTo("20-11111111-2");
        assertThat(new String(comando.getValue().certificadoPem())).isEqualTo("CRT");
        assertThat(new String(comando.getValue().clavePrivadaPem())).isEqualTo("KEY");
    }

    @Test
    void unArchivoFaltanteODatosInvalidosResponden400ConElCampo() throws Exception {
        mvc.perform(autenticado(multipart("/internal/credentials")
                        .file(new MockMultipartFile("private_key", "clave.key", null, "KEY".getBytes()))
                        .param("environment", "test").param("cuit", "20111111112")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("parameter_missing"))
                .andExpect(jsonPath("$.error.param").value("certificate"));

        when(credenciales.registrar(any(), any())).thenThrow(new DatosInvalidosException("cuit", "No coincide"));
        mvc.perform(autenticado(multipart("/internal/credentials")
                        .file(new MockMultipartFile("certificate", "c", null, "C".getBytes()))
                        .file(new MockMultipartFile("private_key", "k", null, "K".getBytes()))
                        .param("environment", "test").param("cuit", "20111111112")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("cuit"));
    }

    @Test
    void creaUnaApiKeyYDevuelveElSecretoUnaSolaVez() throws Exception {
        ApiKeyResumen resumen = new ApiKeyResumen(UUID.randomUUID(), "Clave de test", Ambiente.TEST, "sk_test_AbCd",
                Instant.parse("2026-11-07T00:00:00Z"), null, null);
        when(apiKeys.crear(SESION, Ambiente.TEST, null)).thenReturn(new ApiKeyCreada(resumen, "sk_test_secreto"));
        when(apiKeys.listar(SESION)).thenReturn(List.of(resumen));

        mvc.perform(autenticado(post("/internal/api-keys")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"environment\": \"test\"}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.secret").value("sk_test_secreto"))
                .andExpect(jsonPath("$.prefix").value("sk_test_AbCd"));

        mvc.perform(autenticado(get("/internal/api-keys")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].prefix").value("sk_test_AbCd"))
                .andExpect(jsonPath("$[0].secret").doesNotExist());
    }

    @Test
    void unAmbienteInvalidoResponde400() throws Exception {
        mvc.perform(autenticado(get("/internal/dashboard/summary").param("environment", "prod")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("environment"));
    }

    @Test
    void devuelveElResumenDelPanel() throws Exception {
        when(panel.resumen(SESION, Ambiente.LIVE)).thenReturn(new ResumenPanel(Ambiente.LIVE,
                Instant.parse("2026-11-01T03:00:00Z"), 9, 3, 1, 2, 0.9, 0.5, 1000));

        mvc.perform(autenticado(get("/internal/dashboard/summary")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.environment").value("live"))
                .andExpect(jsonPath("$.invoices_authorized").value(9))
                .andExpect(jsonPath("$.success_rate").value(0.9))
                .andExpect(jsonPath("$.monthly_quota").value(1000));
    }

    private <T extends org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<?>> T autenticado(T pedido) {
        pedido.header("X-Internal-Token", TOKEN).header("X-Session-Token", SESION_TOKEN);
        return pedido;
    }
}
