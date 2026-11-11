package com.invoicing.application.port.in;

import com.invoicing.application.command.AdminSession;
import com.invoicing.domain.billing.Subscription;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Platform admin panel: see every company, suspend or reactivate them, and the audit log. */
public interface PlatformAdminUseCase {

    /**
     * @throws InvalidCredentialsException if the email or password do not match
     * @throws AccountLockedException after too many consecutive failed attempts
     */
    StartedAdminSession startSession(String email, String password);

    /** Idempotent. */
    void closeSession(String sessionToken);

    /** @return empty if the session does not exist, expired, was closed or the admin is disabled */
    Optional<AdminSession> session(String sessionToken);

    AdminProfile profile(AdminSession session);

    PlatformSummary summary();

    List<AdminCompany> companies(String search);

    /**
     * Suspends the company: it immediately loses access to the dashboard and the API. It is audited with
     * the reason.
     *
     * @throws InvalidDataException if the reason is missing
     * @throws ResourceNotFoundException if the company does not exist
     */
    AdminCompany suspend(AdminSession session, UUID companyId, String reason);

    /** @throws ResourceNotFoundException if the company does not exist */
    AdminCompany reactivate(AdminSession session, UUID companyId);

    /**
     * Changes the company's plan. Audited.
     *
     * @param customQuota monthly quota, only for the enterprise plan; null uses the plan's default
     * @throws InvalidDataException if the plan or the quota are not valid
     * @throws ResourceNotFoundException if the company does not exist
     */
    AdminCompany changePlan(AdminSession session, UUID companyId, String plan, Integer customQuota);

    List<AdminAction> activity();

    /** The latest invoices of every company, newest first: what is happening right now. */
    List<LiveInvoice> recentInvoices();

    /**
     * @param origin api, mercadopago or subscription
     * @param error the tax authority's first error, if rejected
     */
    record LiveInvoice(UUID id, Instant createdAt, Instant updatedAt, UUID companyId, String companyName,
            String environment, int voucherType, int pointOfSale, Long number, String status,
            java.math.BigDecimal total, String origin, String error) {
    }

    /** Live invoices and business since a moment, for alerts and the daily summary. */
    record PlatformHealth(long authorized, long rejected, long failed, long retrying, long newCompanies,
            long payments, java.math.BigDecimal collected) {
    }

    record ExpiringCertificate(String companyName, String environment, Instant validUntil) {
    }

    /**
     * Creates the first admin on deploy, from configuration. If one with that email already exists, it is
     * not modified.
     *
     * @return true if it was created
     * @throws InvalidDataException if any value is not valid
     */
    boolean createInitialAdmin(String email, String name, String password);

    record AdminProfile(UUID id, String name, String email) {
    }

    /** @param token returned only once; only its hash is stored */
    record StartedAdminSession(String token, Instant expires, AdminProfile profile) {
    }

    /** @param monthlyInvoices live invoices authorized in the current month, across all companies */
    record PlatformSummary(long companies, long active, long suspended, long monthlyInvoices) {
    }

    enum CompanyStatus {
        ACTIVE("ACTIVE"),
        SUSPENDED("SUSPENDED"),
        CLOSED("CLOSED");

        private final String code;

        CompanyStatus(String code) {
            this.code = code;
        }

        /** Value in the database and the API. */
        public String code() {
            return code;
        }

        public static CompanyStatus from(String code) {
            for (CompanyStatus status : values()) {
                if (status.code.equals(code)) {
                    return status;
                }
            }
            throw new IllegalArgumentException("Unknown company status: " + code);
        }
    }

    /**
     * @param monthlyInvoices live invoices authorized in the current month
     * @param totalInvoices invoices in any environment and status
     */
    record AdminCompany(UUID id, String name, String emailContact, CompanyStatus status, Instant created,
            String owner, String emailOwner, boolean emailVerified, Instant lastLoginAt,
            long activeApiKeys, long monthlyInvoices, long totalInvoices, Subscription subscription) {
    }

    record AdminAction(long id, String adminEmail, String action, UUID companyId, String company, String detail,
            Instant date) {
    }
}
