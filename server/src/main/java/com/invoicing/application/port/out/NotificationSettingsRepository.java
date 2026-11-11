package com.invoicing.application.port.out;

import java.util.UUID;

/** What a company wants to hear about its live invoices by email. */
public interface NotificationSettingsRepository {

    /** The saved settings, or the defaults (alerts on, copies off) if never saved. */
    Settings find(UUID tenantId);

    void save(UUID tenantId, Settings settings);

    /**
     * @param invoiceCopies a copy of each authorized invoice, with its PDF
     * @param copyEmail where the copies go; null for the company's contact email
     * @param failureAlerts an email when an invoice is rejected or fails
     */
    record Settings(boolean invoiceCopies, String copyEmail, boolean failureAlerts) {

        public static final Settings DEFAULT = new Settings(false, null, true);
    }
}
