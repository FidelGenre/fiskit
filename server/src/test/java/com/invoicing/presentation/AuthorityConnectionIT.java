package com.invoicing.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

/** Asistente de conexión contra PostgreSQL real: pedido de certificado, alta sin clave y valores por defecto. */
@SpringBootTest
@AutoConfigureMockMvc
class AuthorityConnectionIT extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CredentialPort activeCredential;

    private UUID tenant;
    private String session;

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
    void withTheGeneratedRequestUploadingTheCertificateIsEnough() throws Exception {
        String response = mvc.perform(internal(post("/internal/authority/certificate-requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"environment": "test", "cuit": "20-11111111-2", "company_name": "Empresa T",
                                 "alias": "fiskit"}""")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filename").value("fiskit-20111111112.csr"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String csr = JsonPath.read(response, "$.csr");

        mvc.perform(internal(get("/internal/authority/settings")))
                .andExpect(jsonPath("$.pending_requests.length()").value(1))
                .andExpect(jsonPath("$.pending_requests[0].cuit").value("20111111112"))
                .andExpect(jsonPath("$.pending_requests[0].alias").value("fiskit"));
        try (Connection connection = adminConnection(); Statement statement = connection.createStatement();
                ResultSet row = statement.executeQuery("""
                        SELECT cuit_ciphertext, private_key_ciphertext FROM credential_requests
                        WHERE tenant_id = '%s'""".formatted(tenant))) {
            assertThat(row.next()).isTrue();
            for (int i = 1; i <= 2; i++) {
                assertThat(new String(row.getBytes(i), StandardCharsets.ISO_8859_1)).doesNotContain("20111111112", "BEGIN");
            }
        }

        byte[] certificate = issueAsTheAuthority(csr);
        mvc.perform(internal(multipart("/internal/credentials")
                        .file(new MockMultipartFile("certificate", "cert.crt", null, certificate))
                        .param("environment", "test")
                        .param("cuit", "20111111112")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("active"));

        assertThat(activeCredential.getActive(tenant, Environment.TEST).certificatePem()).isEqualTo(certificate);
        mvc.perform(internal(get("/internal/authority/settings")))
                .andExpect(jsonPath("$.pending_requests.length()").value(0));
    }

    @Test
    void withoutGeneratedRequestTheKeyIsRequired() throws Exception {
        mvc.perform(internal(multipart("/internal/credentials")
                        .file(new MockMultipartFile("certificate", "cert.crt", null, "x".getBytes()))
                        .param("environment", "test")
                        .param("cuit", "20111111112")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("private_key"));
    }

    @Test
    void storesTheDefaultPointOfSalePerEnvironmentAndCompany() throws Exception {
        mvc.perform(internal(put("/internal/authority/settings/live")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"default_point_of_sale\": 4}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.default_point_of_sale.live").value(4))
                .andExpect(jsonPath("$.default_point_of_sale.test").isEmpty());
        mvc.perform(internal(put("/internal/authority/settings/live")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"default_point_of_sale\": 0}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("default_point_of_sale"));

        createTenant();
        mvc.perform(internal(get("/internal/authority/settings")))
                .andExpect(jsonPath("$.default_point_of_sale.live").isEmpty());
    }

    @Test
    void testingWithoutCertificateFlagsTheFirstStep() throws Exception {
        mvc.perform(internal(post("/internal/authority/connection-test")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"environment\": \"live\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.steps[0].key").value("certificate"))
                .andExpect(jsonPath("$.steps[0].status").value("error"))
                .andExpect(jsonPath("$.steps[1].status").value("skipped"));
    }

    /** Firma el CSR con una CA de prueba, como hace la autoridad fiscal al emitir el certificado. */
    private static byte[] issueAsTheAuthority(String csrPem) throws Exception {
        PKCS10CertificationRequest csr;
        try (PEMParser parser = new PEMParser(new StringReader(csrPem))) {
            csr = (PKCS10CertificationRequest) parser.readObject();
        }
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair ca = generator.generateKeyPair();
        Instant now = Instant.now();
        var holder = new X509v3CertificateBuilder(new X500Name("CN=Autoridad de prueba"), BigInteger.TWO,
                Date.from(now.minus(Duration.ofMinutes(1))), Date.from(now.plus(Duration.ofDays(730))),
                csr.getSubject(), csr.getSubjectPublicKeyInfo())
                .build(new JcaContentSignerBuilder("SHA256withRSA").build(ca.getPrivate()));
        StringWriter pem = new StringWriter();
        try (JcaPEMWriter writer = new JcaPEMWriter(pem)) {
            writer.writeObject(holder);
        }
        return pem.toString().getBytes(StandardCharsets.US_ASCII);
    }

    private <T extends AbstractMockHttpServletRequestBuilder<?>> T internal(T payload) {
        payload.header("X-Internal-Token", INTERNAL_TOKEN).header("X-Session-Token", session);
        return payload;
    }
}
