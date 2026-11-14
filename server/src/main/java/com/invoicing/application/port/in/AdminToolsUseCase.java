package com.invoicing.application.port.in;

import com.invoicing.application.command.AdminSession;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminAction;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminCompany;
import com.invoicing.application.port.in.PlatformAdminUseCase.ExpiringCertificate;
import com.invoicing.application.port.in.PlatformAdminUseCase.LiveInvoice;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * What the admin needs to run the platform beyond the company list: one company's page, the sign-up
 * funnel, billing, system health, support actions, and removing companies.
 */
public interface AdminToolsUseCase {

    /** @throws ResourceNotFoundException if the company does not exist */
    CompanyDetail detail(UUID companyId);

    /** @param days how far back the cohort of sign-ups goes, 1 to 365 */
    Funnel funnel(int days);

    BillingOverview billing();

    SystemHealth system();

    /**
     * Sends the owner a new verification link. Audited.
     *
     * @throws InvalidDataException if the email is already verified or the account is closed
     * @throws ResourceNotFoundException if the company does not exist
     */
    void resendVerification(AdminSession session, UUID companyId);

    /** Marks the owner's email as verified, for someone who could not receive the link. Audited. */
    void markVerified(AdminSession session, UUID companyId);

    /** Sends the owner a link to choose a new password. Audited. */
    void sendPasswordReset(AdminSession session, UUID companyId);

    /**
     * Gives the company a plan until a date; after it, it goes back to Free unless it subscribed. Audited.
     *
     * @throws InvalidDataException if the plan is not a paid one or the date is not in the future
     */
    AdminCompany grantPlan(AdminSession session, UUID companyId, String plan, LocalDate until);

    /**
     * Removes the company. Without live vouchers or payments everything is deleted; otherwise the account
     * is closed and its tax records kept. Audited.
     *
     * @param confirmation the company's name, typed by the admin
     * @throws InvalidDataException if the confirmation does not match or there is an active subscription
     * @throws ResourceNotFoundException if the company does not exist
     */
    Removal remove(AdminSession session, UUID companyId, String confirmation);

    /**
     * Returns granted plans whose date passed to Free, or to the plan they subscribed to meanwhile.
     *
     * @return how many ended
     */
    int endGrantedPlans();

    /** Sign-ups that neither verified nor came back in this many days are shown as idle; nothing deletes them. */
    int UNVERIFIED_DAYS = 30;

    enum Removal {
        DELETED, CLOSED
    }

    /**
     * @param removable what removing it would do: DELETED if it has no live vouchers nor payments
     */
    record CompanyDetail(AdminCompany company, Instant planGrantedUntil, Profile profile,
            List<Connection> connections, List<LiveInvoice> invoices, InvoiceCounts counts, Billing billing,
            List<AdminAction> actions, Removal removable) {
    }

    /** The tax profile the company filled in (Mi empresa). */
    record Profile(String legalName, String vatCondition, String address, LocalDate activityStart) {
    }

    /** @param kind CERTIFICATE or DELEGATED; @param validUntil null for a delegation */
    record Connection(String environment, String kind, String status, Instant validUntil, Instant createdAt) {
    }

    record InvoiceCounts(long liveAuthorized, long liveRejected, long testAuthorized, long testRejected) {
    }

    record Billing(Subscription subscription, List<Payment> payments, List<Overage> overages) {
    }

    record Subscription(UUID companyId, String company, String plan, String status, String payerEmail,
            Instant periodEnd, String planAtPeriodEnd, Instant createdAt) {
    }

    record Payment(String id, UUID companyId, String company, String kind, String plan, BigDecimal amount,
            String status, Instant createdAt) {
    }

    record Overage(UUID companyId, String company, LocalDate period, int extraInvoices, BigDecimal amount,
            String status, Instant dueAt) {
    }

    record Grant(UUID companyId, String company, String plan, Instant until) {
    }

    record BillingOverview(List<Subscription> subscriptions, List<Payment> payments, List<Overage> overages,
            List<Grant> grants, BigDecimal collectedThisMonth) {
    }

    /**
     * Of the companies that signed up in the window, how many reached each step.
     *
     * @param connected connected to the tax authority in any environment
     */
    record Funnel(int days, long signedUp, long verified, long connected, long testInvoice, long liveInvoice,
            long paying, List<DailySignups> daily) {
    }

    record DailySignups(LocalDate day, long companies) {
    }

    /** @param oldestPending when the oldest unsent email was queued; null if none is waiting */
    record SystemHealth(long emailsPending, Instant oldestPending, long emailsFailed, List<FailedEmail> failedEmails,
            long webhooksFailed, long invoicesStuck, long liveRejected, List<ExpiringCertificate> certificates,
            long unverifiedIdle) {
    }

    /** @param recipient partly masked */
    record FailedEmail(String recipient, String subject, String error, Instant createdAt) {
    }
}
