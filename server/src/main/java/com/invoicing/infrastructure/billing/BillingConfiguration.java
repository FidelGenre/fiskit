package com.invoicing.infrastructure.billing;

import com.invoicing.application.port.in.ManageBillingUseCase;
import com.invoicing.application.port.out.BillingRepository;
import com.invoicing.application.port.out.EmailOutboxPort;
import com.invoicing.application.usecase.EmailTemplates;
import com.invoicing.application.port.out.PaymentGatewayPort;
import com.invoicing.application.port.out.QuotaRepository;
import com.invoicing.application.port.out.UserRepository;
import com.invoicing.application.usecase.ManageBillingService;
import com.invoicing.domain.billing.Plan;
import java.time.Clock;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(BillingProperties.class)
public class BillingConfiguration {

    private final ManageBillingUseCase scheduledBilling;

    public BillingConfiguration(@org.springframework.context.annotation.Lazy ManageBillingUseCase billing) {
        this.scheduledBilling = billing;
    }

    @Bean
    public com.invoicing.application.port.out.SellerPaymentsPort sellerPayments(BillingProperties properties,
            @Value("${app.sellers.client-id:}") String clientId, @Value("${app.sellers.client-secret:}") String clientSecret,
            @Value("${app.sellers.redirect-uri}") String redirectUri, Clock clock) {
        return new MercadoPagoSellers(properties.apiUrl(), clientId, clientSecret, redirectUri, clock);
    }

    @Bean
    public com.invoicing.application.port.in.ConnectPaymentsUseCase connectPaymentsUseCase(
            com.invoicing.application.port.out.SellerPaymentsPort sellers,
            com.invoicing.application.port.out.PaymentConnectionRepository connections,
            com.invoicing.application.port.in.IssueInvoiceUseCase issueInvoice,
            com.invoicing.application.port.out.InvoiceRepository invoices,
            com.invoicing.application.port.out.AuthoritySettingsRepository settings,
            com.invoicing.application.port.in.LookupTaxpayerUseCase taxpayers, Clock clock,
            @Value("${app.sellers.client-secret:}") String clientSecret,
            @Value("${app.crypto.kek-base64}") String kek) {
        // The OAuth state is signed with a key derived from secrets only the server knows
        byte[] stateKey = sha256(clientSecret + "|" + kek);
        return new com.invoicing.application.usecase.ConnectPaymentsService(sellers, connections, issueInvoice,
                invoices, settings, taxpayers, clock, stateKey);
    }

    @Bean
    public com.invoicing.application.port.out.StoreOrdersPort storeOrders(
            @Value("${app.stores.api-url}") String apiUrl, @Value("${app.stores.app-id:}") String appId,
            @Value("${app.stores.client-secret:}") String clientSecret,
            @Value("${app.stores.webhook-url}") String webhookUrl, @Value("${app.stores.user-agent}") String userAgent,
            Clock clock) {
        return new TiendanubeStores(apiUrl, appId, clientSecret, webhookUrl, userAgent, clock);
    }

    @Bean
    public com.invoicing.application.port.in.ConnectStoreUseCase connectStoreUseCase(
            com.invoicing.application.port.out.StoreOrdersPort stores,
            com.invoicing.application.port.out.StoreConnectionRepository connections,
            com.invoicing.application.port.in.IssueInvoiceUseCase issueInvoice,
            com.invoicing.application.port.out.InvoiceRepository invoices,
            com.invoicing.application.port.out.AuthoritySettingsRepository settings,
            com.invoicing.application.port.in.LookupTaxpayerUseCase taxpayers, Clock clock,
            @Value("${app.stores.client-secret:}") String clientSecret,
            @Value("${app.crypto.kek-base64}") String kek) {
        byte[] stateKey = sha256("stores|" + clientSecret + "|" + kek);
        return new com.invoicing.application.usecase.ConnectStoreService(stores, connections, issueInvoice, invoices,
                settings, taxpayers, clock, stateKey);
    }

    private static byte[] sha256(String value) {
        try {
            return java.security.MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Bean
    public PaymentGatewayPort paymentGateway(BillingProperties properties) {
        return properties.enabled()
                ? new MercadoPagoGateway(properties.apiUrl(), properties.accessToken(), properties.notificationUrl())
                : new DisabledPaymentGateway();
    }

    @Bean
    public ManageBillingUseCase manageBillingUseCase(PaymentGatewayPort gateway, BillingRepository billing,
            QuotaRepository quotas, UserRepository users, EmailOutboxPort outbox, EmailTemplates templates,
            Clock clock, BillingProperties properties,
            @Value("${app.product-name}") String product, @Value("${app.dashboard-url}") String dashboardUrl,
            @Value("${app.billing.self-invoicing:false}") boolean selfInvoicing,
            @Value("${app.delegation.tenant-id:}") String platformTenantId,
            com.invoicing.application.port.in.IssueInvoiceUseCase issueInvoice,
            com.invoicing.application.port.out.AuthoritySettingsRepository settings,
            com.invoicing.application.port.out.IssuerProfileRepository profiles) {
        String base = dashboardUrl.endsWith("/") ? dashboardUrl.substring(0, dashboardUrl.length() - 1) : dashboardUrl;
        ManageBillingService service = new ManageBillingService(gateway, billing, quotas, users, outbox, templates, clock,
                Map.of(Plan.STARTER, properties.priceStarter(), Plan.PRO, properties.pricePro()),
                Map.of(Plan.STARTER, properties.extraStarter(), Plan.PRO, properties.extraPro()),
                product, base + "/dashboard/billing", properties.enabled());
        // The platform invoices its subscribers only when asked to, and only if it knows its own company
        if (selfInvoicing && platformTenantId != null && !platformTenantId.isBlank()) {
            service.invoicingPaymentsWith(new com.invoicing.application.usecase.SubscriberInvoicer(issueInvoice,
                    settings, profiles, clock, java.util.UUID.fromString(platformTenantId.strip())));
        }
        return service;
    }

    /** Downgrades and cancellations whose paid period ended. Idempotent, so several servers are harmless. */
    @Scheduled(fixedDelayString = "PT15M", initialDelayString = "PT2M")
    void applyScheduledChanges() {
        scheduledBilling.applyScheduledChanges();
    }

    /** Closes the previous month and charges the extra invoices. Idempotent per company and month. */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    void chargeOverages() {
        scheduledBilling.chargeOverages();
    }
}
