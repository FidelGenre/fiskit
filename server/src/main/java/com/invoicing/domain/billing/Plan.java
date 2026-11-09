package com.invoicing.domain.billing;

/**
 * Subscription plan of a company. The quota is the number of live invoices included per month and per
 * issuer CUIT; test invoices are always unlimited.
 */
public enum Plan {
    /** Stops issuing at the quota: the plan is free, so there is nothing to bill the overage to. */
    FREE(50, true),
    /** Keeps issuing past the quota; the extra invoices are billed in the next period. */
    STARTER(500, false),
    PRO(3_000, false),
    /** Quota agreed per contract (custom_monthly_quota). */
    ENTERPRISE(10_000, false);

    private final int defaultQuota;
    private final boolean stopsAtQuota;

    Plan(int defaultQuota, boolean stopsAtQuota) {
        this.defaultQuota = defaultQuota;
        this.stopsAtQuota = stopsAtQuota;
    }

    public int defaultQuota() {
        return defaultQuota;
    }

    public boolean stopsAtQuota() {
        return stopsAtQuota;
    }

    /** Value in the database and the API. */
    public String code() {
        return name();
    }

    public static Plan from(String code) {
        for (Plan plan : values()) {
            if (plan.name().equalsIgnoreCase(code)) {
                return plan;
            }
        }
        throw new IllegalArgumentException("Unknown plan: " + code);
    }
}
