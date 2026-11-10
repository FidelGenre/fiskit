package com.invoicing.application.usecase;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.QuotaExceededException;
import com.invoicing.application.port.out.EmailOutboxPort;
import com.invoicing.application.port.out.QuotaRepository;
import com.invoicing.application.port.out.UserRepository;
import com.invoicing.domain.billing.Subscription;
import com.invoicing.domain.certificate.Environment;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Monthly quota of live invoices per issuer CUIT. Test invoices are never counted. The month follows
 * Argentina time, like the dashboard.
 *
 * <p>The free plan stops at the quota; paid plans keep issuing and the extra invoices are billed later.
 * Both get an email at 80% and at 100%, once per month.
 */
public class InvoiceQuota {

    static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final Logger log = LoggerFactory.getLogger(InvoiceQuota.class);
    private static final int WARNING_PERCENT = 80;
    private static final int FULL_PERCENT = 100;

    private final QuotaRepository quotas;
    private final UserRepository users;
    private final EmailOutboxPort outbox;
    private final EmailTemplates templates;
    private final Clock clock;

    public InvoiceQuota(QuotaRepository quotas, UserRepository users, EmailOutboxPort outbox,
            EmailTemplates templates, Clock clock) {
        this.quotas = quotas;
        this.users = users;
        this.outbox = outbox;
        this.templates = templates;
        this.clock = clock;
    }

    /**
     * @throws QuotaExceededException if the CUIT already reached the quota and the plan stops there, or the
     *     company has extra invoices of a previous month past due
     */
    public void checkCanIssue(TenantContext context, UUID credentialId) {
        if (context.environment() != Environment.LIVE) {
            return;
        }
        Subscription subscription = quotas.subscription(context.tenantId());
        boolean overdue = !subscription.plan().stopsAtQuota()
                && quotas.hasOverdueOverage(context.tenantId(), clock.instant());
        if (!subscription.plan().stopsAtQuota() && !overdue) {
            return;
        }
        int quota = subscription.monthlyQuota();
        if (usage(context.tenantId(), credentialId) >= quota) {
            throw new QuotaExceededException(subscription.plan(), quota, overdue);
        }
    }

    /**
     * Sends the 80% or 100% warning the first time the CUIT crosses it this month. A failure here never
     * affects the invoice, which is already authorized.
     */
    public void afterIssue(TenantContext context, UUID credentialId) {
        if (context.environment() != Environment.LIVE) {
            return;
        }
        try {
            Subscription subscription = quotas.subscription(context.tenantId());
            int quota = subscription.monthlyQuota();
            long used = usage(context.tenantId(), credentialId);
            LocalDate period = monthStart();
            // From the highest: jumping straight past 100% sends only that email
            if (used >= quota) {
                if (quotas.registerNotice(context.tenantId(), credentialId, period, FULL_PERCENT)) {
                    quotas.registerNotice(context.tenantId(), credentialId, period, WARNING_PERCENT);
                    notifyOwners(context.tenantId(), subscription, used, true);
                }
            } else if (used * 100 >= (long) quota * WARNING_PERCENT
                    && quotas.registerNotice(context.tenantId(), credentialId, period, WARNING_PERCENT)) {
                notifyOwners(context.tenantId(), subscription, used, false);
            }
        } catch (RuntimeException e) {
            log.warn("Could not check the quota warnings for tenant {}", context.tenantId(), e);
        }
    }

    /** Live invoices of the CUIT this month. */
    public long usage(UUID tenantId, UUID credentialId) {
        return quotas.liveUsage(tenantId, credentialId, monthStart().atStartOfDay(ARGENTINA).toInstant());
    }

    public Subscription subscription(UUID tenantId) {
        return quotas.subscription(tenantId);
    }

    private LocalDate monthStart() {
        return LocalDate.now(clock.withZone(ARGENTINA)).withDayOfMonth(1);
    }

    private void notifyOwners(UUID tenantId, Subscription subscription, long used, boolean full) {
        for (var owner : users.activeProfilesOfCompany(tenantId)) {
            outbox.enqueue(templates.quota(owner.email(), owner.name(), subscription, used, full, owner.locale()));
        }
    }
}
