package com.facturacion.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.facturacion.application.port.out.CredencialPort;
import com.facturacion.application.port.out.CredencialNoConfiguradaException;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.support.CredencialesDePrueba;
import com.facturacion.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

/** API interna del dashboard contra PostgreSQL real: cifrado de sobre, RLS y API keys. */
@SpringBootTest
@AutoConfigureMockMvc
class PanelInternoIT extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CredencialPort credencialActiva;

    private UUID tenant;
    private String sesion;

    /** Cada test usa una empresa nueva, creada por el alta real, y entra con su sesión. */
    @BeforeEach
    void crearTenant() throws Exception {
        String respuesta = mvc.perform(post("/internal/auth/signup").header("X-Client-Ip", ipAleatoria())
                        .header("X-Internal-Token", TOKEN_INTERNO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"company_name": "Empresa T", "name": "N", "email": "%s@t.test",
                                 "password": "contraseña-de-prueba"}""".formatted(UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        tenant = UUID.fromString(JsonPath.read(respuesta, "$.account.company_id"));
        sesion = JsonPath.read(respuesta, "$.session_token");
    }

    @Test
    void subeElCertificadoCifradoYLoDescifraParaEmitir() throws Exception {
        CredencialesDePrueba certificado = CredencialesDePrueba.vigentes();
        subir(certificado, "20-11111111-2")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cuit").value("20111111112"))
                .andExpect(jsonPath("$.status").value("active"));

        CredencialDescifrada activa = credencialActiva.obtenerActiva(tenant, Ambiente.TEST);
        assertThat(activa.cuit()).isEqualTo(20111111112L);
        assertThat(activa.certificadoPem()).isEqualTo(certificado.certificadoPem());
        assertThat(activa.clavePrivadaPem()).isEqualTo(certificado.clavePkcs8Pem());

        // En la base no hay nada legible
        try (Connection conexion = conexionAdmin(); Statement sentencia = conexion.createStatement();
                ResultSet fila = sentencia.executeQuery("""
                        SELECT cuit_ciphertext, certificate_ciphertext, private_key_ciphertext
                        FROM credentials WHERE tenant_id = '%s'""".formatted(tenant))) {
            assertThat(fila.next()).isTrue();
            for (int i = 1; i <= 3; i++) {
                String crudo = new String(fila.getBytes(i), StandardCharsets.ISO_8859_1);
                assertThat(crudo).doesNotContain("20111111112", "BEGIN");
            }
        }
        assertThatThrownBy(() -> credencialActiva.obtenerActiva(tenant, Ambiente.LIVE))
                .isInstanceOf(CredencialNoConfiguradaException.class);
    }

    @Test
    void subirOtroCertificadoDelMismoCuitReemplazaAlAnterior() throws Exception {
        subir(CredencialesDePrueba.vigentes(), "20111111112").andExpect(status().isCreated());
        CredencialesDePrueba nuevo = CredencialesDePrueba.vigentes();
        subir(nuevo, "20111111112").andExpect(status().isCreated());

        mvc.perform(interno(get("/internal/credentials")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("active"))
                .andExpect(jsonPath("$[1].status").value("replaced"));
        assertThat(credencialActiva.obtenerActiva(tenant, Ambiente.TEST).certificadoPem())
                .isEqualTo(nuevo.certificadoPem());
    }

    @Test
    void unCertificadoDeOtroCuitSeRechaza() throws Exception {
        subir(CredencialesDePrueba.vigentes(), "33693450239")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("cuit"));
    }

    @Test
    void creaUsaYRevocaUnaApiKey() throws Exception {
        String creada = mvc.perform(interno(post("/internal/api-keys")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"environment\": \"test\", \"name\": \"CI\"}")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String secreto = JsonPath.read(creada, "$.secret");
        String id = JsonPath.read(creada, "$.id");

        // La clave nueva abre la API pública: la factura no existe, pero la petición está autenticada
        mvc.perform(get("/v1/invoices/" + UUID.randomUUID()).header("Authorization", "Bearer " + secreto))
                .andExpect(status().isNotFound());

        mvc.perform(interno(get("/internal/api-keys")))
                .andExpect(jsonPath("$[0].name").value("CI"))
                .andExpect(jsonPath("$[0].secret").doesNotExist())
                .andExpect(jsonPath("$[0].last_used_at").isNotEmpty());

        mvc.perform(interno(post("/internal/api-keys/" + id + "/revoke"))).andExpect(status().isOk());
        mvc.perform(get("/v1/invoices/" + UUID.randomUUID()).header("Authorization", "Bearer " + secreto))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void elResumenCuentaSoloLasFacturasDelTenantYAmbiente() throws Exception {
        subir(CredencialesDePrueba.vigentes(), "20111111112").andExpect(status().isCreated());
        try (Connection conexion = conexionAdmin(); Statement sentencia = conexion.createStatement()) {
            String plantilla = """
                    INSERT INTO invoices (tenant_id, credential_id, environment, issuer_cuit_hash, request_hash,
                        point_of_sale, voucher_type, voucher_number, voucher_date, concept, receiver_doc_type,
                        receiver_doc_number, receiver_vat_condition_id, total_amount, request_payload, status,
                        cae, cae_due_date)
                    SELECT tenant_id, id, environment, cuit_hash, '\\x00', 1, 11, %s, current_date, 1, 99, 0, 5, 10,
                        '{}', '%s', %s, %s
                    FROM credentials WHERE tenant_id = '%s'
                    """;
            sentencia.execute(plantilla.formatted("1", "AUTHORIZED", "'12345678901234'", "current_date", tenant));
            sentencia.execute(plantilla.formatted("2", "AUTHORIZED", "'12345678901235'", "current_date", tenant));
            sentencia.execute(plantilla.formatted("NULL", "REJECTED", "NULL", "NULL", tenant));
        }

        mvc.perform(interno(get("/internal/dashboard/summary").param("environment", "test")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoices_authorized").value(2))
                .andExpect(jsonPath("$.invoices_rejected").value(1))
                .andExpect(jsonPath("$.success_rate").value(2.0 / 3));
        mvc.perform(interno(get("/internal/dashboard/summary").param("environment", "live")))
                .andExpect(jsonPath("$.invoices_authorized").value(0))
                .andExpect(jsonPath("$.success_rate").isEmpty());
    }

    @Test
    void otroTenantNoVeLasCredenciales() throws Exception {
        subir(CredencialesDePrueba.vigentes(), "20111111112").andExpect(status().isCreated());
        UUID original = tenant;
        crearTenant();

        mvc.perform(interno(get("/internal/credentials"))).andExpect(jsonPath("$.length()").value(0));
        assertThat(original).isNotEqualTo(tenant);
    }

    private org.springframework.test.web.servlet.ResultActions subir(CredencialesDePrueba certificado, String cuit)
            throws Exception {
        return mvc.perform(interno(multipart("/internal/credentials")
                .file(new MockMultipartFile("certificate", "cert.crt", null, certificado.certificadoPem()))
                .file(new MockMultipartFile("private_key", "clave.key", null, certificado.clavePkcs8Pem()))
                .param("environment", "test")
                .param("cuit", cuit)));
    }

    private <T extends AbstractMockHttpServletRequestBuilder<?>> T interno(T pedido) {
        pedido.header("X-Internal-Token", TOKEN_INTERNO).header("X-Session-Token", sesion);
        return pedido;
    }
}
