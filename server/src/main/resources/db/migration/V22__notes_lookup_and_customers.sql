-- Credit and debit notes are found from the invoice they modify through their associated vouchers, so the
-- list can show what was credited or added to each invoice.
CREATE INDEX idx_invoices_associated ON invoices USING gin ((request_payload -> 'associatedVouchers') jsonb_path_ops);

-- What the company corrected about a customer (name, email, address). The customer itself comes from its
-- invoices; these values win over the ones on the latest invoice, for example the email for reminders.
CREATE TABLE customer_overrides (
    tenant_id       uuid        NOT NULL REFERENCES tenants (id),
    environment     text        NOT NULL CHECK (environment IN ('TEST', 'LIVE')),
    document_type   smallint    NOT NULL,
    document_number bigint      NOT NULL CHECK (document_number > 0),
    name            text        CHECK (length(name) <= 200),
    email           text        CHECK (length(email) <= 254),
    address         text        CHECK (length(address) <= 300),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, environment, document_type, document_number)
);

ALTER TABLE customer_overrides ENABLE ROW LEVEL SECURITY;
ALTER TABLE customer_overrides FORCE  ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON customer_overrides
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

GRANT SELECT, INSERT, UPDATE, DELETE ON customer_overrides TO invoicing_app;
