-- What each company wants to hear about its live invoices: a copy of each one with its PDF, and an
-- alert when one is rejected or fails. The alert is on by default; the copies are opt-in.
CREATE TABLE notification_settings (
    tenant_id       uuid        PRIMARY KEY REFERENCES tenants (id),
    invoice_copies  boolean     NOT NULL DEFAULT false,
    copy_email      text        CHECK (length(copy_email) <= 254),
    failure_alerts  boolean     NOT NULL DEFAULT true,
    updated_at      timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE notification_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE notification_settings FORCE  ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON notification_settings
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

GRANT SELECT, INSERT, UPDATE, DELETE ON notification_settings TO invoicing_app;
