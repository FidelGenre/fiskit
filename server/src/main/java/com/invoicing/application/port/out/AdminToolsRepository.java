package com.invoicing.application.port.out;

import com.invoicing.application.port.in.AdminToolsUseCase.Billing;
import com.invoicing.application.port.in.AdminToolsUseCase.BillingOverview;
import com.invoicing.application.port.in.AdminToolsUseCase.Connection;
import com.invoicing.application.port.in.AdminToolsUseCase.Funnel;
import com.invoicing.application.port.in.AdminToolsUseCase.InvoiceCounts;
import com.invoicing.application.port.in.AdminToolsUseCase.Profile;
import com.invoicing.application.port.in.AdminToolsUseCase.SystemHealth;
import com.invoicing.application.port.in.PlatformAdminUseCase.LiveInvoice;
import com.invoicing.domain.billing.Plan;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Cross-company reads and the removal of companies, for the admin tools. */
public interface AdminToolsRepository {

    Optional<Instant> planGrantedUntil(UUID companyId);

    Optional<Profile> profile(UUID companyId);

    List<Connection> connections(UUID companyId);

    List<LiveInvoice> invoices(UUID companyId, int limit);

    InvoiceCounts counts(UUID companyId);

    List<com.invoicing.application.port.in.PlatformAdminUseCase.AdminAction> actions(UUID companyId, int limit);

    Billing billing(UUID companyId);

    /** @return true if it has a live voucher (not rejected) or a payment: it can only be closed */
    boolean hasTaxRecords(UUID companyId);

    boolean hasActiveSubscription(UUID companyId);

    /** @param from start of the window; @param zone the time zone days are counted in */
    Funnel funnel(Instant from, int days, java.time.ZoneId zone);

    /** @param monthStart to add up what was collected this month */
    BillingOverview billingOverview(Instant monthStart, int limit);

    /** @param since for failures and rejections; @param stuckBefore invoices still in flight since before it */
    SystemHealth system(Instant since, Instant stuckBefore, Instant certificatesBefore, Instant unverifiedBefore);

    /** @return the owner's user id, if the company has one */
    Optional<UUID> owner(UUID companyId);

    /** @return true if it changed */
    boolean markVerified(UUID userId);

    void grantPlan(UUID companyId, Plan plan, Instant until);

    /** Deletes everything the company has. Fails if it has live vouchers or payments. */
    void purge(UUID companyId);

    /** Closes the company: no access, no keys, no certificate material; tax records stay. */
    void close(UUID companyId);

    /** Sign-ups that never verified nor came back since {@code before}, without tax records. */
    List<UUID> staleUnverified(Instant before);

    /** Returns granted plans that ended to Free, unless the company has an active subscription. */
    int endGrants(Instant now);
}
