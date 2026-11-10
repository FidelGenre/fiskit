-- Printable voucher: the issuer's data that goes on the PDF, and the optional details of each invoice
-- (receiver's name, items, notes) that ARCA does not receive. They stay out of request_payload, which
-- is hashed for idempotency.

ALTER TABLE invoices ADD COLUMN document_details jsonb;

CREATE TABLE issuer_profiles (
    tenant_id       uuid        PRIMARY KEY REFERENCES tenants (id),
    legal_name      text        NOT NULL CHECK (length(legal_name) BETWEEN 1 AND 200),
    trade_name      text        CHECK (length(trade_name) <= 200),
    address         text        NOT NULL CHECK (length(address) BETWEEN 1 AND 300),
    vat_condition   text        NOT NULL CHECK (vat_condition IN ('MONOTRIBUTO', 'REGISTERED', 'EXEMPT')),
    gross_income    text        CHECK (length(gross_income) <= 50),
    activity_start  date,
    updated_at      timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE issuer_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE issuer_profiles FORCE  ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON issuer_profiles
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

GRANT SELECT, INSERT, UPDATE, DELETE ON issuer_profiles TO invoicing_app;
