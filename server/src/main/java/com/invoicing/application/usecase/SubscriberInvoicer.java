package com.invoicing.application.usecase;

import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.IssueInvoiceUseCase;
import com.invoicing.application.port.in.IssueResult;
import com.invoicing.application.port.out.AuthoritySettingsRepository;
import com.invoicing.application.port.out.IssuerProfileRepository;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.Amounts;
import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.domain.invoice.InvoiceConcept;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.IssuerProfile;
import com.invoicing.domain.invoice.PrintDetails;
import com.invoicing.domain.invoice.Receiver;
import com.invoicing.domain.invoice.ServicePeriod;
import com.invoicing.domain.invoice.VoucherKind;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The platform invoices its own subscribers: each approved payment becomes a Factura C from the platform
 * company (a monotributista) to the subscriber, issued through the platform itself and emailed with its
 * PDF. The idempotency key is the payment id, so a repeated notification never issues twice; if the tax
 * authority is down, the background retries finish it.
 */
public class SubscriberInvoicer implements PaymentInvoicer {

    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    /** Final consumer (RG 5616). */
    private static final int FINAL_CONSUMER = 5;
    private static final Logger log = LoggerFactory.getLogger(SubscriberInvoicer.class);

    private final IssueInvoiceUseCase issue;
    private final AuthoritySettingsRepository settings;
    private final IssuerProfileRepository profiles;
    private final Clock clock;
    private final UUID platformTenantId;

    /** @param platformTenantId the platform company, which issues the invoices */
    public SubscriberInvoicer(IssueInvoiceUseCase issue, AuthoritySettingsRepository settings,
            IssuerProfileRepository profiles, Clock clock, UUID platformTenantId) {
        this.issue = issue;
        this.settings = settings;
        this.profiles = profiles;
        this.clock = clock;
        this.platformTenantId = platformTenantId;
    }

    @Override
    public void paid(UUID tenantId, String paymentId, BigDecimal amount, String description) {
        if (tenantId.equals(platformTenantId) || amount == null || amount.signum() <= 0) {
            return;
        }
        try {
            int pointOfSale = settings.defaultPointOfSale(platformTenantId, Environment.LIVE)
                    .orElseThrow(() -> new IllegalStateException("The platform has no default live point of sale"));
            LocalDate today = LocalDate.now(clock.withZone(ARGENTINA));
            BigDecimal total = amount.setScale(2, java.math.RoundingMode.HALF_UP);
            InvoiceData data = new InvoiceData(pointOfSale, VoucherKind.INVOICE_C, InvoiceConcept.SERVICES, today,
                    new Receiver(DocumentKind.FINAL_CONSUMER, 0, FINAL_CONSUMER),
                    new Amounts(total, null, total, null, null, null), List.of(),
                    new ServicePeriod(today, today, today), null, List.of());
            String name = profiles.find(tenantId).map(IssuerProfile::legalName).orElse(null);
            String email = profiles.contactEmail(tenantId).orElse(null);
            PrintDetails details = new PrintDetails(name, null, email,
                    List.of(new PrintDetails.LineItem(description, BigDecimal.ONE, total)), "Pago " + paymentId);
            IssueResult result = issue.issue(new TenantContext(platformTenantId, Environment.LIVE),
                    new IssueInvoiceCommand("billing:" + paymentId, data, details));
            log.info("Payment {} of tenant {} invoiced: {} {}", paymentId, tenantId, result.status(), result.number());
        } catch (RuntimeException e) {
            // The payment is already recorded; the invoice can be issued by hand from the dashboard
            log.error("Could not invoice payment {} of tenant {}: {}", paymentId, tenantId, e.getMessage());
        }
    }
}
