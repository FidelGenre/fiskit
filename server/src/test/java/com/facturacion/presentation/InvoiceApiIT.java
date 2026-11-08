package com.facturacion.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.facturacion.application.port.out.AutenticacionAutoridadPort;
import com.facturacion.application.port.out.CredencialPort;
import com.facturacion.application.port.out.FacturacionAutoridadPort;
import com.facturacion.application.port.out.FacturacionAutoridadPort.RespuestaCae;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.TicketAcceso;
import com.facturacion.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** HTTP de punta a punta contra PostgreSQL: API keys reales, RLS y aislamiento por ambiente. */
@SpringBootTest
@AutoConfigureMockMvc
class InvoiceApiIT extends PostgresIntegrationTest {

    private static final String CUERPO = """
            {"point_of_sale": 1, "voucher_type": "invoice_c", "concept": "products", "date": "2026-11-07",
             "receiver": {"document_type": "final_consumer", "document_number": 0, "vat_condition_id": 5},
             "amounts": {"total": 50, "net": 50}}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CredencialPort credenciales;

    @MockitoBean
    private AutenticacionAutoridadPort autenticacion;

    @MockitoBean
    private FacturacionAutoridadPort wsfe;

    private String claveTest;
    private String claveLive;
    private String claveOtroTenant;
    private String claveRevocada;

    @BeforeEach
    void preparar() throws Exception {
        UUID tenant = UUID.randomUUID();
        UUID otroTenant = UUID.randomUUID();
        UUID credencial = UUID.randomUUID();
        claveTest = clave("test");
        claveLive = clave("live");
        claveOtroTenant = clave("test");
        claveRevocada = clave("test");
        try (Connection conexion = conexionAdmin(); Statement sentencia = conexion.createStatement()) {
            sentencia.execute("INSERT INTO tenants (id, legal_name, contact_email) VALUES ('%s', 'A', 'a@a'), ('%s', 'B', 'b@b')"
                    .formatted(tenant, otroTenant));
            sentencia.execute("""
                    INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                        certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id, certificate_sha256,
                        valid_from, valid_until)
                    VALUES ('%s', '%s', 'TEST', '\\x00', '\\x01', '\\x00', '\\x00', '\\x00', 'k', '\\x00',
                        now(), now() + interval '1 year')
                    """.formatted(credencial, tenant));
            insertarClave(conexion, tenant, "TEST", claveTest, false);
            insertarClave(conexion, tenant, "LIVE", claveLive, false);
            insertarClave(conexion, otroTenant, "TEST", claveOtroTenant, false);
            insertarClave(conexion, tenant, "TEST", claveRevocada, true);
        }
        when(credenciales.obtenerActiva(any(), any())).thenReturn(new CredencialDescifrada(
                credencial, tenant, Ambiente.TEST, 20999999995L, new byte[0], new byte[0], new byte[32]));
        when(autenticacion.obtenerTicket(any(), any()))
                .thenReturn(new TicketAcceso("T", "S", Instant.now(), Instant.now().plus(Duration.ofHours(12))));
        when(wsfe.ultimoAutorizado(any(), any(), anyInt(), any())).thenReturn(7L);
        when(wsfe.solicitarCae(any(), any(), any(), anyLong()))
                .thenReturn(new RespuestaCae(true, "76451234567890", LocalDate.of(2026, 11, 17), List.of(), List.of()));
    }

    @Test
    void emiteYConsultaUnaFacturaPorHttp() throws Exception {
        String respuesta = mvc.perform(post("/v1/invoices")
                        .header("Authorization", "Bearer " + claveTest)
                        .header("Idempotency-Key", "pedido-1")
                        .contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value(8))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String id = JsonPath.read(respuesta, "$.id");

        mvc.perform(get("/v1/invoices/" + id).header("Authorization", "Bearer " + claveTest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("authorized"))
                .andExpect(jsonPath("$.voucher_type").value("invoice_c"))
                .andExpect(jsonPath("$.cae").value("76451234567890"));

        assertThat(ultimoUso(claveTest)).isNotNull();
    }

    @Test
    void unaFacturaNoEsVisibleDesdeOtroAmbienteNiOtroTenant() throws Exception {
        String respuesta = mvc.perform(post("/v1/invoices").header("Authorization", "Bearer " + claveTest)
                        .contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String id = JsonPath.read(respuesta, "$.id");

        mvc.perform(get("/v1/invoices/" + id).header("Authorization", "Bearer " + claveLive))
                .andExpect(status().isNotFound());
        mvc.perform(get("/v1/invoices/" + id).header("Authorization", "Bearer " + claveOtroTenant))
                .andExpect(status().isNotFound());
    }

    @Test
    void unaClaveRevocadaNoTieneAcceso() throws Exception {
        mvc.perform(get("/v1/invoices/" + UUID.randomUUID()).header("Authorization", "Bearer " + claveRevocada))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("api_key_invalid"));
    }

    @Test
    void laDocumentacionOpenApiUsaLosMismosNombresQueLaApi() throws Exception {
        String documento = mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(documento)
                .contains("\"point_of_sale\"", "\"vat_condition_id\"", "\"authority_errors\"", "\"cae_due_date\"")
                .doesNotContain("\"pointOfSale\"", "\"authorityErrors\"", "\"caeDueDate\"")
                // La API interna del dashboard no se publica / The dashboard's internal API is not published
                .doesNotContain("/internal/");
    }

    private static String clave(String ambiente) {
        return "sk_" + ambiente + "_" + UUID.randomUUID().toString().replace("-", "");
    }

    private static void insertarClave(Connection conexion, UUID tenant, String ambiente, String clave, boolean revocada)
            throws Exception {
        try (PreparedStatement insercion = conexion.prepareStatement("""
                INSERT INTO api_keys (tenant_id, name, environment, key_prefix, key_hash, revoked_at)
                VALUES (?, 'prueba', ?, ?, ?, ?)
                """)) {
            insercion.setObject(1, tenant);
            insercion.setString(2, ambiente);
            insercion.setString(3, clave.substring(0, 12));
            insercion.setBytes(4, MessageDigest.getInstance("SHA-256").digest(clave.getBytes(StandardCharsets.UTF_8)));
            insercion.setObject(5, revocada ? java.time.OffsetDateTime.now() : null);
            insercion.executeUpdate();
        }
    }

    private static Object ultimoUso(String clave) throws Exception {
        try (Connection conexion = conexionAdmin();
                PreparedStatement consulta = conexion.prepareStatement(
                        "SELECT last_used_at FROM api_keys WHERE key_hash = ?")) {
            consulta.setBytes(1, MessageDigest.getInstance("SHA-256").digest(clave.getBytes(StandardCharsets.UTF_8)));
            try (ResultSet fila = consulta.executeQuery()) {
                fila.next();
                return fila.getObject(1);
            }
        }
    }
}
