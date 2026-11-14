package com.invoicing.infrastructure.config;

import com.invoicing.application.port.in.AuthenticateApiKeyUseCase;
import com.invoicing.application.port.in.AuthenticateDashboardUseCase;
import com.invoicing.application.port.in.GetInvoiceUseCase;
import com.invoicing.application.port.in.InvoiceDocumentUseCase;
import com.invoicing.application.port.in.ManageWebhooksUseCase;
import com.invoicing.application.port.out.WebhookRepository;
import com.invoicing.application.usecase.ManageWebhooksService;
import com.invoicing.application.port.out.InvoicePdfPort;
import com.invoicing.application.port.out.IssuerProfileRepository;
import com.invoicing.application.usecase.InvoiceDocumentService;
import com.invoicing.application.port.in.DashboardQueryUseCase;
import com.invoicing.application.port.in.IssueInvoiceUseCase;
import com.invoicing.application.port.in.ManageApiKeysUseCase;
import com.invoicing.application.port.in.ManageCredentialsUseCase;
import com.invoicing.application.port.in.ReconcileInvoicesUseCase;
import com.invoicing.application.usecase.ReconcileInvoicesService;
import com.invoicing.application.port.out.ApiKeyRepository;
import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.application.port.out.NumberingLockPort;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.CredentialRepository;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.AuthorityInvoicingPort;
import com.invoicing.application.port.out.DashboardRepository;
import com.invoicing.application.port.out.PasswordHasherPort;
import com.invoicing.application.port.out.UsageCounterPort;
import com.invoicing.application.port.in.RateLimitUseCase;
import com.invoicing.application.usecase.RateLimitService;
import com.invoicing.application.port.out.SessionRepository;
import com.invoicing.application.port.out.UserRepository;
import com.invoicing.application.port.in.ManageAccountUseCase;
import com.invoicing.application.usecase.ManageAccountService;
import com.invoicing.application.port.out.CertificateValidatorPort;
import com.invoicing.application.usecase.AuthenticateApiKeyService;
import com.invoicing.application.usecase.AuthenticateDashboardService;
import com.invoicing.application.usecase.GetInvoiceService;
import com.invoicing.application.usecase.DashboardQueryService;
import com.invoicing.application.usecase.IssueInvoiceService;
import com.invoicing.application.usecase.ManageApiKeysService;
import com.invoicing.application.usecase.ManageCredentialsService;
import com.invoicing.application.port.in.PlatformAdminUseCase;
import com.invoicing.application.port.in.AccountRecoveryUseCase;
import com.invoicing.application.port.out.AdminRepository;
import com.invoicing.application.port.out.EmailOutboxPort;
import com.invoicing.application.port.out.PlatformRepository;
import com.invoicing.application.port.out.EmailTokenRepository;
import com.invoicing.application.usecase.PlatformAdminService;
import com.invoicing.application.usecase.AccountNotifier;
import com.invoicing.application.usecase.EmailTemplates;
import com.invoicing.application.usecase.AccountRecoveryService;
import com.invoicing.application.port.in.ConnectAuthorityUseCase;
import com.invoicing.application.port.out.AuthoritySettingsRepository;
import com.invoicing.application.port.out.CertificateRequestGeneratorPort;
import com.invoicing.application.port.out.CertificateRequestRepository;
import com.invoicing.application.usecase.ConnectAuthorityService;
import com.invoicing.application.port.out.QuotaRepository;
import com.invoicing.application.usecase.InvoiceQuota;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Creates the use cases, so the application layer does not depend on Spring. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({DashboardProperties.class, ReconciliationProperties.class, RateLimitProperties.class,
        AdminProperties.class})
public class UseCaseConfiguration {

    @Bean
    public IssueInvoiceService issueInvoiceService(
            CredentialPort credentials,
            AuthorityAuthenticationPort authentication,
            AuthorityInvoicingPort wsfe,
            InvoiceRepository invoices,
            NumberingLockPort lock,
            InvoiceQuota quota,
            Clock clock,
            InvoiceDocumentService documents) {
        return new IssueInvoiceService(credentials, authentication, wsfe, invoices, lock, quota, clock, documents);
    }

    @Bean
    public EmailTemplates emailTemplates(@Value("${app.product-name}") String product,
            @Value("${app.dashboard-url}") String dashboardUrl) {
        return new EmailTemplates(product, dashboardUrl);
    }

    @Bean
    public InvoiceQuota invoiceQuota(QuotaRepository quotas, UserRepository users, EmailOutboxPort outbox,
            EmailTemplates templates, Clock clock) {
        return new InvoiceQuota(quotas, users, outbox, templates, clock);
    }

    @Bean
    public ReconcileInvoicesUseCase reconcileInvoicesUseCase(
            CredentialPort credentials,
            AuthorityAuthenticationPort authentication,
            AuthorityInvoicingPort wsfe,
            InvoiceRepository invoices,
            NumberingLockPort lock,
            Clock clock,
            ReconciliationProperties properties) {
        return new ReconcileInvoicesService(credentials, authentication, wsfe, invoices, lock, clock,
                properties.minAge(), properties.batchSize());
    }

    @Bean
    public GetInvoiceUseCase getInvoiceUseCase(InvoiceRepository invoices) {
        return new GetInvoiceService(invoices);
    }

    @Bean
    public InvoiceDocumentService invoiceDocumentService(InvoiceRepository invoices, CredentialPort credentials,
            IssuerProfileRepository profiles, InvoicePdfPort pdf, EmailOutboxPort outbox, EmailTemplates templates,
            com.invoicing.application.port.out.NotificationSettingsRepository notifications) {
        return new InvoiceDocumentService(invoices, credentials, profiles, pdf, outbox, templates, notifications);
    }

    @Bean
    public com.invoicing.application.port.in.IssueNoteUseCase issueNoteUseCase(InvoiceRepository invoices,
            CredentialPort credentials, IssueInvoiceUseCase issuer,
            com.invoicing.application.port.out.InvoiceCollectionRepository collections,
            com.invoicing.application.port.out.InvoiceBookRepository book, Clock clock) {
        return new com.invoicing.application.usecase.IssueNoteService(invoices, credentials, issuer, collections,
                book, clock);
    }

    @Bean
    public com.invoicing.application.port.in.CollectionUseCase collectionUseCase(
            com.invoicing.application.port.out.InvoiceCollectionRepository collections, InvoiceRepository invoices,
            InvoiceDocumentService documents, com.invoicing.application.port.out.InvoiceBookRepository book,
            Clock clock) {
        return new com.invoicing.application.usecase.CollectionService(collections, invoices, documents, book, clock);
    }

    @Bean
    public com.invoicing.application.port.in.InvoiceBookUseCase invoiceBookUseCase(
            com.invoicing.application.port.out.InvoiceBookRepository book, InvoiceRepository invoices, Clock clock) {
        return new com.invoicing.application.usecase.InvoiceBookService(book, invoices, clock);
    }

    @Bean
    public com.invoicing.application.port.in.MonthlyExportUseCase monthlyExportUseCase(DashboardRepository dashboard,
            InvoiceRepository invoices, InvoiceDocumentService documents) {
        return new com.invoicing.application.usecase.MonthlyExportService(dashboard, invoices, documents);
    }

    @Bean
    public com.invoicing.application.port.in.LookupTaxpayerUseCase lookupTaxpayerUseCase(CredentialPort credentials,
            AuthorityAuthenticationPort authentication,
            com.invoicing.application.port.out.TaxpayerRegistryPort registry, Clock clock) {
        return new com.invoicing.application.usecase.LookupTaxpayerService(credentials, authentication, registry, clock);
    }

    @Bean
    public ManageWebhooksUseCase manageWebhooksUseCase(WebhookRepository webhooks) {
        return new ManageWebhooksService(webhooks);
    }

    @Bean
    public AuthenticateApiKeyUseCase authenticateApiKeyUseCase(ApiKeyRepository apiKeys, Clock clock) {
        return new AuthenticateApiKeyService(apiKeys, clock);
    }

    @Bean
    public AuthenticateDashboardUseCase authenticateDashboardUseCase(SessionRepository sessions, Clock clock,
            DashboardProperties properties) {
        return new AuthenticateDashboardService(sessions, clock, properties.internalToken());
    }

    @Bean
    public RateLimitUseCase rateLimitUseCase(UsageCounterPort counter, Clock clock, RateLimitProperties properties) {
        return new RateLimitService(counter, clock, properties.limits());
    }

    @Bean
    public AccountNotifier accountNotifier(EmailTokenRepository tokens, EmailOutboxPort outbox, Clock clock,
            EmailTemplates templates) {
        return new AccountNotifier(tokens, outbox, templates, clock);
    }

    @Bean
    public ManageAccountUseCase manageAccountUseCase(UserRepository users, SessionRepository sessions,
            PasswordHasherPort hash, AccountNotifier notifier, Clock clock, DashboardProperties properties) {
        return new ManageAccountService(users, sessions, hash, notifier, clock, properties.sessionDuration());
    }

    @Bean
    public AccountRecoveryUseCase accountRecoveryUseCase(UserRepository users, SessionRepository sessions,
            EmailTokenRepository tokens, PasswordHasherPort hash, AccountNotifier notifier, Clock clock) {
        return new AccountRecoveryService(users, sessions, tokens, hash, notifier, clock);
    }

    @Bean
    public PlatformAdminUseCase platformAdminUseCase(AdminRepository admins,
            PlatformRepository platform, PasswordHasherPort hash, Clock clock, AdminProperties properties) {
        return new PlatformAdminService(admins, platform, hash, clock, properties.sessionDuration());
    }

    @Bean
    public com.invoicing.application.port.in.AdminToolsUseCase adminToolsUseCase(
            com.invoicing.application.port.out.AdminToolsRepository tools, PlatformRepository platform,
            UserRepository users, AccountNotifier notifier, Clock clock) {
        return new com.invoicing.application.usecase.AdminToolsService(tools, platform, users, notifier, clock);
    }

    @Bean
    public com.invoicing.application.usecase.PlatformMonitorService platformMonitorService(PlatformRepository platform,
            EmailOutboxPort outbox, EmailTemplates templates, Clock clock,
            @Value("${app.admin.bootstrap-email:}") String adminEmail) {
        return new com.invoicing.application.usecase.PlatformMonitorService(platform, outbox, templates, clock,
                adminEmail);
    }

    @Bean
    public com.invoicing.application.port.in.ContactUseCase contactUseCase(
            com.invoicing.application.port.out.ContactRequestRepository requests, EmailOutboxPort outbox,
            EmailTemplates templates, @Value("${app.admin.bootstrap-email:}") String adminEmail) {
        return new com.invoicing.application.usecase.ContactService(requests, outbox, templates, adminEmail);
    }

    @Bean
    public ManageCredentialsUseCase manageCredentialsUseCase(CertificateValidatorPort validator,
            CredentialRepository credentials, CertificateRequestRepository requests, Clock clock) {
        return new ManageCredentialsService(validator, credentials, requests, clock);
    }

    @Bean
    public ConnectAuthorityUseCase connectAuthorityUseCase(CertificateRequestGeneratorPort generator,
            CertificateRequestRepository requests, AuthoritySettingsRepository settings,
            CredentialPort credentials, CredentialRepository summaries, AuthorityAuthenticationPort authentication,
            AuthorityInvoicingPort invoicing, EmailOutboxPort outbox, EmailTemplates templates, UserRepository users,
            @Value("${app.admin.bootstrap-email:}") String platformAdminEmail, Clock clock) {
        return new ConnectAuthorityService(generator, requests, settings, credentials, summaries,
                authentication, invoicing, outbox, templates, users, platformAdminEmail, clock);
    }

    @Bean
    public ManageApiKeysUseCase manageApiKeysUseCase(ApiKeyRepository apiKeys) {
        return new ManageApiKeysService(apiKeys);
    }

    @Bean
    public DashboardQueryUseCase dashboardQueryUseCase(DashboardRepository dashboard, Clock clock, QuotaRepository quotas) {
        return new DashboardQueryService(dashboard, clock, quotas);
    }
}
