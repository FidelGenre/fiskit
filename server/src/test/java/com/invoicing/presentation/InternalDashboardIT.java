package com.invoicing.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.CredentialNotConfiguredException;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.support.TestCredentials;
import com.invoicing.support.PostgresIntegrationTest;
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

/** Dashboard internal API against a real PostgreSQL: envelope encryption, RLS and API keys. */
@SpringBootTest
@AutoConfigureMockMvc
class InternalDashboardIT extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CredentialPort activeCredential;

    private UUID tenant;
    private String session;

    /** Each test uses a new company, created through the real sign-up, and logs in with its session. */
    @BeforeEach
    void createTenant() throws Exception {
        String response = mvc.perform(post("/internal/auth/signup").header("X-Client-Ip", randomIp())
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"company_name": "Empresa T", "name": "N", "email": "%s@t.test",
                                 "password": "contraseña-de-prueba"}""".formatted(UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        tenant = UUID.fromString(JsonPath.read(response, "$.account.company_id"));
        session = JsonPath.read(response, "$.session_token");
    }

    @Test
    void uploadsTheEncryptedCertificateAndDecryptsItToIssue() throws Exception {
        TestCredentials certificate = TestCredentials.valid();
        upload(certificate, "20-11111111-2")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cuit").value("20111111112"))
                .andExpect(jsonPath("$.status").value("active"));

        DecryptedCredential active = activeCredential.getActive(tenant, Environment.TEST);
        assertThat(active.cuit()).isEqualTo(20111111112L);
        assertThat(active.certificatePem()).isEqualTo(certificate.certificatePem());
        assertThat(active.privateKeyPem()).isEqualTo(certificate.pkcs8KeyPem());

        // Nothing readable in the database
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement();
                ResultSet row = statement.executeQuery("""
                        SELECT cuit_ciphertext, certificate_ciphertext, private_key_ciphertext
                        FROM credentials WHERE tenant_id = '%s'""".formatted(tenant))) {
            assertThat(row.next()).isTrue();
            for (int i = 1; i <= 3; i++) {
                String raw = new String(row.getBytes(i), StandardCharsets.ISO_8859_1);
                assertThat(raw).doesNotContain("20111111112", "BEGIN");
            }
        }
        assertThatThrownBy(() -> activeCredential.getActive(tenant, Environment.LIVE))
                .isInstanceOf(CredentialNotConfiguredException.class);
    }

    @Test
    void uploadingAnotherCertificateForTheSameCuitReplacesThePreviousOne() throws Exception {
        upload(TestCredentials.valid(), "20111111112").andExpect(status().isCreated());
        TestCredentials next = TestCredentials.valid();
        upload(next, "20111111112").andExpect(status().isCreated());

        mvc.perform(internal(get("/internal/credentials")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("active"))
                .andExpect(jsonPath("$[1].status").value("replaced"));
        assertThat(activeCredential.getActive(tenant, Environment.TEST).certificatePem())
                .isEqualTo(next.certificatePem());
    }

    @Test
    void certificateForAnotherCuitIsRejected() throws Exception {
        upload(TestCredentials.valid(), "33693450239")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("cuit"));
    }

    @Test
    void createsUsesAndRevokesAnApiKey() throws Exception {
        String created = mvc.perform(internal(post("/internal/api-keys")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"environment\": \"test\", \"name\": \"CI\"}")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String secret = JsonPath.read(created, "$.secret");
        String id = JsonPath.read(created, "$.id");

        // The new key opens the public API: the invoice does not exist, but the request is authenticated
        mvc.perform(get("/v1/invoices/" + UUID.randomUUID()).header("Authorization", "Bearer " + secret))
                .andExpect(status().isNotFound());

        mvc.perform(internal(get("/internal/api-keys")))
                .andExpect(jsonPath("$[0].name").value("CI"))
                .andExpect(jsonPath("$[0].secret").doesNotExist())
                .andExpect(jsonPath("$[0].last_used_at").isNotEmpty());

        mvc.perform(internal(post("/internal/api-keys/" + id + "/revoke"))).andExpect(status().isOk());
        mvc.perform(get("/v1/invoices/" + UUID.randomUUID()).header("Authorization", "Bearer " + secret))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void summaryCountsOnlyTheTenantAndEnvironmentInvoices() throws Exception {
        upload(TestCredentials.valid(), "20111111112").andExpect(status().isCreated());
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            String template = """
                    INSERT INTO invoices (tenant_id, credential_id, environment, issuer_cuit_hash, request_hash,
                        point_of_sale, voucher_type, voucher_number, voucher_date, concept, receiver_doc_type,
                        receiver_doc_number, receiver_vat_condition_id, total_amount, request_payload, status,
                        cae, cae_due_date)
                    SELECT tenant_id, id, environment, cuit_hash, '\\x00', 1, 11, %s, current_date, 1, 99, 0, 5, 10,
                        '{}', '%s', %s, %s
                    FROM credentials WHERE tenant_id = '%s'
                    """;
            statement.execute(template.formatted("1", "AUTHORIZED", "'12345678901234'", "current_date", tenant));
            statement.execute(template.formatted("2", "AUTHORIZED", "'12345678901235'", "current_date", tenant));
            statement.execute(template.formatted("NULL", "REJECTED", "NULL", "NULL", tenant));
        }

        mvc.perform(internal(get("/internal/dashboard/summary").param("environment", "test")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoices_authorized").value(2))
                .andExpect(jsonPath("$.invoices_rejected").value(1))
                .andExpect(jsonPath("$.success_rate").value(2.0 / 3));
        mvc.perform(internal(get("/internal/dashboard/summary").param("environment", "live")))
                .andExpect(jsonPath("$.invoices_authorized").value(0))
                .andExpect(jsonPath("$.success_rate").isEmpty());
    }

    @Test
    void anotherTenantCannotSeeTheCredentials() throws Exception {
        upload(TestCredentials.valid(), "20111111112").andExpect(status().isCreated());
        UUID original = tenant;
        createTenant();

        mvc.perform(internal(get("/internal/credentials"))).andExpect(jsonPath("$.length()").value(0));
        assertThat(original).isNotEqualTo(tenant);
    }

    private org.springframework.test.web.servlet.ResultActions upload(TestCredentials certificate, String cuit)
            throws Exception {
        return mvc.perform(internal(multipart("/internal/credentials")
                .file(new MockMultipartFile("certificate", "cert.crt", null, certificate.certificatePem()))
                .file(new MockMultipartFile("private_key", "clave.key", null, certificate.pkcs8KeyPem()))
                .param("environment", "test")
                .param("cuit", cuit)));
    }

    private <T extends AbstractMockHttpServletRequestBuilder<?>> T internal(T payload) {
        payload.header("X-Internal-Token", INTERNAL_TOKEN).header("X-Session-Token", session);
        return payload;
    }
}
