-- =============================================================================
-- V10: billing the live invoices issued past the plan's monthly quota.
--
-- Each paid company gets one row per closed month. Rows with nothing to charge
-- are kept too (status NONE), so the month is never computed twice.
-- =============================================================================

CREATE TABLE overage_charges (
    tenant_id       uuid          NOT NULL REFERENCES tenants (id),
    period          date          NOT NULL,                -- first day of the month (Argentina)
    plan            text          NOT NULL,                -- plan the month was measured against
    extra_invoices  integer       NOT NULL CHECK (extra_invoices >= 0),
    amount          numeric(15,2) NOT NULL CHECK (amount >= 0),
    status          text          NOT NULL CHECK (status IN ('NONE', 'PENDING', 'PAID')),
    due_at          timestamptz,                           -- after it, issuing stops at the quota
    paid_at         timestamptz,
    created_at      timestamptz   NOT NULL DEFAULT now(),
    updated_at      timestamptz   NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, period)
);

CREATE INDEX idx_overage_charges_pending
    ON overage_charges (tenant_id, due_at)
    WHERE status = 'PENDING';

CREATE TRIGGER trg_overage_charges_updated_at
    BEFORE UPDATE ON overage_charges
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

ALTER TABLE billing_payments DROP CONSTRAINT billing_payments_kind_check;
ALTER TABLE billing_payments ADD CONSTRAINT billing_payments_kind_check
    CHECK (kind IN ('UPGRADE', 'RECURRING', 'OVERAGE'));

GRANT SELECT, INSERT, UPDATE ON overage_charges TO invoicing_app;
