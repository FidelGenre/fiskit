package com.invoicing.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.AuthorityInvoicingPort;
import com.invoicing.application.port.out.AuthorityInvoicingPort.CaeResponse;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.support.PostgresIntegrationTest;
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

    private static final String BODY = """
            {"point_of_sale": 1, "voucher_type": "invoice_c", "concept": "products", "date": "2026-11-07",
             "receiver": {"document_type": "final_consumer", "document_number": 0, "vat_condition_id": 5},
             "amounts": {"total": 50, "net": 50}}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CredentialPort credentials;

    @MockitoBean
    private AuthorityAuthenticationPort authentication;

    @MockitoBean
    private AuthorityInvoicingPort wsfe;

    private String keyTest;
    private String keyLive;
    private String otherTenantKey;
    private String keyRevoked;

    @BeforeEach
    void prepare() throws Exception {
        UUID tenant = UUID.randomUUID();
        UUID otherTenant = UUID.randomUUID();
        UUID credential = UUID.randomUUID();
        keyTest = key("test");
        keyLive = key("live");
        otherTenantKey = key("test");
        keyRevoked = key("test");
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO tenants (id, legal_name, contact_email) VALUES ('%s', 'A', 'a@a'), ('%s', 'B', 'b@b')"
                    .formatted(tenant, otherTenant));
            statement.execute("""
                    INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                        certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id, certificate_sha256,
                        valid_from, valid_until)
                    VALUES ('%s', '%s', 'TEST', '\\x00', '\\x01', '\\x00', '\\x00', '\\x00', 'k', '\\x00',
                        now(), now() + interval '1 year')
                    """.formatted(credential, tenant));
            insertKey(connection, tenant, "TEST", keyTest, false);
            insertKey(connection, tenant, "LIVE", keyLive, false);
            insertKey(connection, otherTenant, "TEST", otherTenantKey, false);
            insertKey(connection, tenant, "TEST", keyRevoked, true);
        }
        when(credentials.getActive(any(), any())).thenReturn(new DecryptedCredential(
                credential, tenant, Environment.TEST, 20999999995L, new byte[0], new byte[0], new byte[32]));
        when(authentication.getTicket(any(), any()))
                .thenReturn(new AccessTicket("T", "S", Instant.now(), Instant.now().plus(Duration.ofHours(12))));
        when(wsfe.lastAuthorized(any(), any(), anyInt(), any())).thenReturn(7L);
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenReturn(new CaeResponse(true, "76451234567890", LocalDate.of(2026, 11, 17), List.of(), List.of()));
    }

    @Test
    void issuesAndRetrievesAnInvoiceOverHttp() throws Exception {
        String response = mvc.perform(post("/v1/invoices")
                        .header("Authorization", "Bearer " + keyTest)
                        .header("Idempotency-Key", "pedido-1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value(8))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String id = JsonPath.read(response, "$.id");

        mvc.perform(get("/v1/invoices/" + id).header("Authorization", "Bearer " + keyTest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("authorized"))
                .andExpect(jsonPath("$.voucher_type").value("invoice_c"))
                .andExpect(jsonPath("$.cae").value("76451234567890"));

        assertThat(lastUsedAt(keyTest)).isNotNull();
    }

    @Test
    void invoiceIsNotVisibleFromAnotherEnvironmentOrTenant() throws Exception {
        String response = mvc.perform(post("/v1/invoices").header("Authorization", "Bearer " + keyTest)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String id = JsonPath.read(response, "$.id");

        mvc.perform(get("/v1/invoices/" + id).header("Authorization", "Bearer " + keyLive))
                .andExpect(status().isNotFound());
        mvc.perform(get("/v1/invoices/" + id).header("Authorization", "Bearer " + otherTenantKey))
                .andExpect(status().isNotFound());
    }

    @Test
    void revokedKeyHasNoAccess() throws Exception {
        mvc.perform(get("/v1/invoices/" + UUID.randomUUID()).header("Authorization", "Bearer " + keyRevoked))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("api_key_invalid"));
    }

    @Test
    void openApiDocsUseTheSameNamesAsTheApi() throws Exception {
        String document = mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(document)
                .contains("\"point_of_sale\"", "\"vat_condition_id\"", "\"authority_errors\"", "\"cae_due_date\"")
                .doesNotContain("\"pointOfSale\"", "\"authorityErrors\"", "\"caeDueDate\"")
                // La API interna del dashboard no se publica / The dashboard's internal API is not published
                .doesNotContain("/internal/");
    }

    private static String key(String environment) {
        return "sk_" + environment + "_" + UUID.randomUUID().toString().replace("-", "");
    }

    private static void insertKey(Connection connection, UUID tenant, String environment, String key, boolean revoked)
            throws Exception {
        try (PreparedStatement insertion = connection.prepareStatement("""
                INSERT INTO api_keys (tenant_id, name, environment, key_prefix, key_hash, revoked_at)
                VALUES (?, 'prueba', ?, ?, ?, ?)
                """)) {
            insertion.setObject(1, tenant);
            insertion.setString(2, environment);
            insertion.setString(3, key.substring(0, 12));
            insertion.setBytes(4, MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)));
            insertion.setObject(5, revoked ? java.time.OffsetDateTime.now() : null);
            insertion.executeUpdate();
        }
    }

    private static Object lastUsedAt(String key) throws Exception {
        try (Connection connection = adminConnection();
                PreparedStatement query = connection.prepareStatement(
                        "SELECT last_used_at FROM api_keys WHERE key_hash = ?")) {
            query.setBytes(1, MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)));
            try (ResultSet row = query.executeQuery()) {
                row.next();
                return row.getObject(1);
            }
        }
    }
}
