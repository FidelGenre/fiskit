package com.invoicing.application.port.out;

import com.invoicing.application.port.in.PlatformAdminUseCase.AdminAction;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminCompany;
import com.invoicing.application.port.in.PlatformAdminUseCase.CompanyStatus;
import com.invoicing.application.port.in.PlatformAdminUseCase.PlatformSummary;
import com.invoicing.domain.billing.Subscription;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Cross-company data for the admin panel. It is the only cross-company read: it uses a read-only
 * permission the database enables per transaction.
 */
public interface PlatformRepository {

    /** @param from start of the current month, to count the month's invoices */
    PlatformSummary summary(Instant from);

    /** @param search text to look for in the name or email; empty returns all */
    List<AdminCompany> companies(String search, Instant from, int limit);

    Optional<AdminCompany> company(UUID companyId, Instant from);

    /** Changes the status only if it is currently {@code current}. @return true if it changed */
    boolean changeStatus(UUID companyId, CompanyStatus current, CompanyStatus next);

    /** @return true if it changed */
    boolean changePlan(UUID companyId, Subscription subscription);

    void registerAction(UUID adminId, String action, UUID companyId, String detail);

    List<AdminAction> actions(int limit);

    List<com.invoicing.application.port.in.PlatformAdminUseCase.LiveInvoice> recentInvoices(int limit);

    com.invoicing.application.port.in.PlatformAdminUseCase.PlatformHealth health(Instant since);

    /** Active certificates that expire before {@code before}, soonest first. */
    List<com.invoicing.application.port.in.PlatformAdminUseCase.ExpiringCertificate> expiringCertificates(Instant before);
}
