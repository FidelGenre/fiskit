package com.invoicing.application.usecase;

import com.invoicing.application.port.out.QuotaRepository;
import com.invoicing.domain.billing.Subscription;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Quota double: a fixed plan and usage, and the warnings registered like the primary key does. */
class InMemoryQuotas implements QuotaRepository {

    Subscription subscription = Subscription.free();
    long usage;
    boolean overdue;
    final List<Instant> usageQueries = new ArrayList<>();
    final Set<String> notices = new HashSet<>();

    @Override
    public Subscription subscription(UUID tenantId) {
        return subscription;
    }

    @Override
    public long liveUsage(UUID tenantId, UUID credentialId, Instant from) {
        usageQueries.add(from);
        return usage;
    }

    @Override
    public List<Long> authorizedUsagePerCuit(UUID tenantId, Instant from, Instant to) {
        return List.of(usage);
    }

    @Override
    public boolean hasOverdueOverage(UUID tenantId, Instant now) {
        return overdue;
    }

    @Override
    public boolean registerNotice(UUID tenantId, UUID credentialId, LocalDate period, int threshold) {
        return notices.add(tenantId + "/" + credentialId + "/" + period + "/" + threshold);
    }
}
