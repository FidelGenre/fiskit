-- Invoices the company collects later (it invoices first and the customer pays by transfer): when the
-- payment is due, whether it was paid, and the reminders sent to the customer. Only invoices the
-- company chose to follow have a row.

CREATE TABLE invoice_collections (
    invoice_id       uuid        PRIMARY KEY,
    tenant_id        uuid        NOT NULL,
    due_date         date,
    auto_remind      boolean     NOT NULL DEFAULT false,
    paid_at          timestamptz,
    reminders_sent   integer     NOT NULL DEFAULT 0 CHECK (reminders_sent >= 0),
    last_reminder_at timestamptz,
    created_at       timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (tenant_id, invoice_id) REFERENCES invoices (tenant_id, id)
);

CREATE INDEX idx_invoice_collections_due ON invoice_collections (tenant_id, due_date) WHERE paid_at IS NULL;

ALTER TABLE invoice_collections ENABLE ROW LEVEL SECURITY;
ALTER TABLE invoice_collections FORCE  ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON invoice_collections
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

GRANT SELECT, INSERT, UPDATE, DELETE ON invoice_collections TO invoicing_app;
