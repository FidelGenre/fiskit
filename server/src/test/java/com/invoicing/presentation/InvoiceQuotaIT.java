package com.invoicing.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.application.port.out.AuthorityInvoicingPort;
import com.invoicing.application.port.out.AuthorityInvoicingPort.CaeResponse;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.support.PostgresIntegrationTest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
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

/**
 * The monthly quota against PostgreSQL: it is shared by every company that issues with the same CUIT,
 * even though Row Level Security hides their invoices from each other.
 */
@SpringBootTest
@AutoConfigureMockMvc
class InvoiceQuotaIT extends PostgresIntegrationTest {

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

    private UUID tenant;
    private UUID otherTenant;
    private String keyLive;
    private String keyTest;

    @BeforeEach
    void prepare() throws Exception {
        tenant = UUID.randomUUID();
        otherTenant = UUID.randomUUID();
        UUID credential = UUID.randomUUID();
        UUID otherCredential = UUID.randomUUID();
        UUID testCredential = UUID.randomUUID();
        // Same CUIT hash in both companies; unique per test run so other tests do not add to it
        String cuitHash = HexFormat.of().formatHex(sha256(UUID.randomUUID().toString()));
        keyLive = "sk_live_" + UUID.randomUUID().toString().replace("-", "");
        keyTest = "sk_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO tenants (id, legal_name, contact_email) VALUES ('%s', 'A', 'a@a'), ('%s', 'B', 'b@b')"
                    .formatted(tenant, otherTenant));
            insertCredential(statement, credential, tenant, "LIVE", cuitHash);
            insertCredential(statement, otherCredential, otherTenant, "LIVE", cuitHash);
            insertCredential(statement, testCredential, tenant, "TEST", cuitHash);
            // 49 live invoices of that CUIT this month, issued from the OTHER company
            statement.execute("""
                    INSERT INTO invoices (tenant_id, credential_id, environment, issuer_cuit_hash, request_hash,
                        status, point_of_sale, voucher_type, voucher_number, voucher_date, concept,
                        receiver_doc_type, receiver_doc_number, receiver_vat_condition_id, total_amount,
                        request_payload, cae, cae_due_date)
                    SELECT '%s', '%s', 'LIVE', '\\x%s', '\\x00', 'AUTHORIZED', 1, 11, n, current_date, 1, 99, 0, 5,
                        50, '{}', '76451234567890', current_date
                    FROM generate_series(1, 49) AS n
                    """.formatted(otherTenant, otherCredential, cuitHash));
            insertKey(connection, tenant, "LIVE", keyLive);
            insertKey(connection, tenant, "TEST", keyTest);
        }
        when(credentials.getActive(any(), eq(Environment.LIVE))).thenReturn(new DecryptedCredential(
                credential, tenant, Environment.LIVE, 20999999995L, new byte[0], new byte[0], new byte[32]));
        when(credentials.getActive(any(), eq(Environment.TEST))).thenReturn(new DecryptedCredential(
                testCredential, tenant, Environment.TEST, 20999999995L, new byte[0], new byte[0], new byte[32]));
        when(authentication.getTicket(any(), any()))
                .thenReturn(new AccessTicket("T", "S", Instant.now(), Instant.now().plus(Duration.ofHours(12))));
        when(wsfe.lastAuthorized(any(), any(), anyInt(), any())).thenReturn(100L, 101L, 102L, 103L);
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenReturn(new CaeResponse(true, "76451234567890", LocalDate.of(2026, 11, 17), List.of(), List.of()));
    }

    @Test
    void freePlanStopsWhenTheCuitReachesFiftyAcrossCompanies() throws Exception {
        issue(keyLive, "invoice-50").andExpect(status().isOk());

        issue(keyLive, "invoice-51")
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error.code").value("monthly_quota_exceeded"));
        // A retry of the invoice that did go through still gets its result
        issue(keyLive, "invoice-50").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("authorized"));
        // Test invoices are never limited
        issue(keyTest, "test-1").andExpect(status().isOk());

        assertThat(notices()).containsExactly(80, 100);
    }

    @Test
    void paidPlanKeepsIssuing() throws Exception {
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement()) {
            statement.execute("UPDATE tenants SET plan = 'STARTER' WHERE id = '%s'".formatted(tenant));
        }

        issue(keyLive, "invoice-50").andExpect(status().isOk());
        issue(keyLive, "invoice-51").andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions issue(String key, String idempotencyKey)
            throws Exception {
        return mvc.perform(post("/v1/invoices")
                .header("Authorization", "Bearer " + key)
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON).content(BODY));
    }

    private List<Integer> notices() throws Exception {
        try (Connection connection = adminConnection();
                PreparedStatement query = connection.prepareStatement(
                        "SELECT threshold FROM quota_notices WHERE tenant_id = ? ORDER BY threshold")) {
            query.setObject(1, tenant);
            try (ResultSet rs = query.executeQuery()) {
                List<Integer> thresholds = new java.util.ArrayList<>();
                while (rs.next()) {
                    thresholds.add(rs.getInt(1));
                }
                return thresholds;
            }
        }
    }

    private static void insertCredential(Statement statement, UUID id, UUID tenant, String environment,
            String cuitHash) throws Exception {
        statement.execute("""
                INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                    certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id, certificate_sha256,
                    valid_from, valid_until)
                VALUES ('%s', '%s', '%s', '\\x00', '\\x%s', '\\x00', '\\x00', '\\x00', 'k', '\\x00',
                    now(), now() + interval '1 year')
                """.formatted(id, tenant, environment, cuitHash));
    }

    private static void insertKey(Connection connection, UUID tenant, String environment, String key)
            throws Exception {
        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT INTO api_keys (tenant_id, name, environment, key_prefix, key_hash) VALUES (?, 'k', ?, ?, ?)
                """)) {
            insert.setObject(1, tenant);
            insert.setString(2, environment);
            insert.setString(3, key.substring(0, 12));
            insert.setBytes(4, sha256(key));
            insert.executeUpdate();
        }
    }

    private static byte[] sha256(String text) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
    }
}
