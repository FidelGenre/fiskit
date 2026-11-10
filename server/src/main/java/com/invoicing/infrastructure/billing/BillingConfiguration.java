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
