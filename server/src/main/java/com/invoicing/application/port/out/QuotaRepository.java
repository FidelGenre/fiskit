package com.invoicing.application.port.out;

import com.invoicing.domain.billing.Subscription;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Plans and the live invoice usage they are measured against. */
public interface QuotaRepository {

    Subscription subscription(UUID tenantId);

    /**
     * Live invoices of the credential's CUIT created since {@code from} that are authorized or may be,
     * counted across every company: a second account for the same CUIT shares the quota.
     */
    long liveUsage(UUID tenantId, UUID credentialId, Instant from);

    /**
     * Authorized live invoices in {@code [from, to)} of each CUIT the company has a live credential for,
     * counted across every company like {@link #liveUsage}.
     */
    List<Long> authorizedUsagePerCuit(UUID tenantId, Instant from, Instant to);

    /** True if the company has extra invoices to pay whose due date already passed. */
    boolean hasOverdueOverage(UUID tenantId, Instant now);

    /**
     * Records that the warning for that threshold was sent.
     *
     * @return true only the first time for that company, credential, month and threshold
     */
    boolean registerNotice(UUID tenantId, UUID credentialId, LocalDate period, int threshold);
}
