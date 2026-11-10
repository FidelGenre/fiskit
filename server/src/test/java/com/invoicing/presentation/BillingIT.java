package com.invoicing.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.invoicing.application.port.out.BillingRepository;
import com.invoicing.application.port.out.BillingRepository.OverageCharge;
import com.invoicing.application.port.out.BillingRepository.OverageStatus;
import com.invoicing.application.port.out.PaymentGatewayPort;
import com.invoicing.application.port.out.QuotaRepository;
import com.invoicing.domain.billing.Plan;
import com.invoicing.application.port.out.PaymentGatewayPort.Checkout;
import com.invoicing.application.port.out.PaymentGatewayPort.ProviderPayment;
import com.invoicing.application.port.out.PaymentGatewayPort.ProviderSubscription;
import com.invoicing.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Paying for a plan against PostgreSQL: the dashboard asks for the checkout, Mercado Pago (mocked)
 * notifies the webhook, and the company's plan changes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.billing.access-token=APP_USR-test")
class BillingIT extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PaymentGatewayPort gateway;

    @Autowired
    private BillingRepository billingRepository;

    @Autowired
    private QuotaRepository quotas;

    @Test
    void subscribingAndUpgradingThroughTheWebhook() throws Exception {
        String[] account = signUp();
        String session = account[0];
        String tenant = account[1];
        when(gateway.createSubscription(anyString(), anyString(), any(), anyString(), anyString()))
                .thenReturn(new Checkout("sub-" + tenant, "https://mp.test/checkout"));

        mvc.perform(dashboard(post("/internal/billing/plan"), session)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"plan\": \"starter\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkout_url").value("https://mp.test/checkout"));
        assertThat(plan(tenant)).isEqualTo("FREE");

        Instant nextCharge = Instant.now().plus(30, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        when(gateway.subscription("sub-" + tenant))
                .thenReturn(new ProviderSubscription("sub-" + tenant, "sub:" + tenant + ":STARTER", "authorized", nextCharge));
        mvc.perform(post("/webhooks/mercadopago").param("type", "subscription_preapproval").param("data.id", "sub-" + tenant))
                .andExpect(status().isOk());
        assertThat(plan(tenant)).isEqualTo("STARTER");

        when(gateway.createPayment(anyString(), anyString(), any(), anyString(), anyString()))
                .thenReturn(new Checkout("pref-1", "https://mp.test/pay"));
        String response = mvc.perform(dashboard(get("/internal/billing"), session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("starter"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(new BigDecimal(JsonPath.read(response, "$.upgrade_charges.pro").toString()))
                .isBetween(new BigDecimal("16000"), new BigDecimal("17000"));

        mvc.perform(dashboard(post("/internal/billing/plan"), session)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"plan\": \"pro\"}"))
                .andExpect(jsonPath("$.checkout_url").value("https://mp.test/pay"));
        String paymentId = "pay-" + tenant;
        when(gateway.payment(paymentId)).thenReturn(new ProviderPayment(paymentId,
                "upgrade:" + tenant + ":PRO:sub-" + tenant, true, new BigDecimal("16500"), null));
        mvc.perform(post("/webhooks/mercadopago").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\": \"payment\", \"data\": {\"id\": \"" + paymentId + "\"}}"))
                .andExpect(status().isOk());

        assertThat(plan(tenant)).isEqualTo("PRO");
        verify(gateway).changeAmount(eq("sub-" + tenant), eq(new BigDecimal("30000")), anyString());
    }

    @Test
    void extraInvoicesArePaidThroughTheWebhook() throws Exception {
        String[] account = signUp();
        String session = account[0];
        String tenant = account[1];
        UUID tenantId = UUID.fromString(tenant);
        LocalDate period = LocalDate.parse("2026-10-01");
        Instant start = Instant.parse("2026-10-01T03:00:00Z");
        execute("UPDATE tenants SET plan = 'STARTER' WHERE id = ?::uuid", tenant);

        assertThat(billingRepository.overageToClose(period, start)).contains(tenantId);
        assertThat(quotas.authorizedUsagePerCuit(tenantId, start, Instant.parse("2026-11-01T03:00:00Z"))).isEmpty();
        assertThat(billingRepository.saveOverage(new OverageCharge(tenantId, period, Plan.STARTER, 120,
                new BigDecimal("3600"), OverageStatus.PENDING, Instant.now().minus(1, ChronoUnit.DAYS)))).isTrue();
        assertThat(billingRepository.overageToClose(period, start)).doesNotContain(tenantId);
        assertThat(quotas.hasOverdueOverage(tenantId, Instant.now())).isTrue();

        mvc.perform(dashboard(get("/internal/billing"), session))
                .andExpect(jsonPath("$.pending_overages[0].period").value("2026-10"))
                .andExpect(jsonPath("$.pending_overages[0].extra_invoices").value(120))
                .andExpect(jsonPath("$.pending_overages[0].overdue").value(true))
                .andExpect(jsonPath("$.extra_prices.starter").value(30));

        when(gateway.createPayment(anyString(), anyString(), any(), anyString(), anyString()))
                .thenReturn(new Checkout("pref-2", "https://mp.test/overage"));
        mvc.perform(dashboard(post("/internal/billing/overage"), session)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"period\": \"2026-10\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkout_url").value("https://mp.test/overage"));

        String paymentId = "over-" + tenant;
        when(gateway.payment(paymentId)).thenReturn(new ProviderPayment(paymentId,
                "overage:" + tenant + ":2026-10-01", true, new BigDecimal("3600"), null));
        mvc.perform(post("/webhooks/mercadopago").param("type", "payment").param("data.id", paymentId))
                .andExpect(status().isOk());

        assertThat(quotas.hasOverdueOverage(tenantId, Instant.now())).isFalse();
        mvc.perform(dashboard(get("/internal/billing"), session))
                .andExpect(jsonPath("$.pending_overages").isEmpty());
    }

    private static void execute(String sql, String parameter) throws Exception {
        try (Connection connection = adminConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, parameter);
            statement.executeUpdate();
        }
    }

    /** @return the session token and the company id */
    private String[] signUp() throws Exception {
        String email = "billing-" + System.nanoTime() + "@example.com";
        String response = mvc.perform(post("/internal/auth/signup")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-Client-Ip", "10.77." + (System.nanoTime() % 250) + ".1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"company_name": "Acme", "name": "Ana", "email": "%s", "password": "a-long-password-123"}
                                """.formatted(email)))
                .andExpect(status().is2xxSuccessful())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return new String[] {JsonPath.read(response, "$.session_token"), JsonPath.read(response, "$.account.company_id")};
    }

    private static <T extends org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<?>> T
            dashboard(T request, String session) {
        request.header("X-Internal-Token", INTERNAL_TOKEN).header("X-Session-Token", session);
        return request;
    }

    private static String plan(String tenant) throws Exception {
        try (Connection connection = adminConnection();
                PreparedStatement query = connection.prepareStatement("SELECT plan FROM tenants WHERE id = ?::uuid")) {
            query.setString(1, tenant);
            try (ResultSet rs = query.executeQuery()) {
                rs.next();
                return rs.getString(1);
            }
        }
    }
}
