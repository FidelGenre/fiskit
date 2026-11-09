package com.invoicing.domain.billing;

import java.util.Objects;

/**
 * A company's plan and its effective monthly quota.
 *
 * @param customQuota only for ENTERPRISE; null uses the plan's default
 */
public record Subscription(Plan plan, Integer customQuota) {

    public Subscription {
        Objects.requireNonNull(plan, "plan");
        if (customQuota != null && customQuota <= 0) {
            throw new IllegalArgumentException("customQuota must be positive");
        }
    }

    public static Subscription free() {
        return new Subscription(Plan.FREE, null);
    }

    public int monthlyQuota() {
        return plan == Plan.ENTERPRISE && customQuota != null ? customQuota : plan.defaultQuota();
    }
}
