-- =============================================================================
-- V8: subscription plans and the monthly invoice quota.
--
-- The quota counts live invoices per issuer CUIT, across every company: opening
-- a second account for the same CUIT does not reset it. Additive only.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- Plan of each company. custom_monthly_quota is only used by the ENTERPRISE plan.
-- -----------------------------------------------------------------------------
ALTER TABLE tenants
    ADD COLUMN plan text NOT NULL DEFAULT 'FREE'
        CHECK (plan IN ('FREE', 'STARTER', 'PRO', 'ENTERPRISE')),
    ADD COLUMN custom_monthly_quota integer CHECK (custom_monthly_quota > 0);

-- -----------------------------------------------------------------------------
-- Counting a CUIT's invoices across companies. The quota check sets
-- app.quota_check for its own transaction and runs only a count(*): no invoice
-- data from another company leaves the database.
-- -----------------------------------------------------------------------------
CREATE POLICY quota_check_read ON invoices
    FOR SELECT
    USING (current_setting('app.quota_check', true) = 'on');

CREATE INDEX idx_invoices_live_issuer
    ON invoices (issuer_cuit_hash, created_at)
    WHERE environment = 'LIVE';

-- -----------------------------------------------------------------------------
-- quota_notices: the 80% and 100% warning emails, sent once per company, CUIT
-- and month. The primary key makes concurrent requests send a single email.
-- -----------------------------------------------------------------------------
CREATE TABLE quota_notices (
    tenant_id     uuid        NOT NULL REFERENCES tenants (id),
    credential_id uuid        NOT NULL,
    period        date        NOT NULL,     -- first day of the month, Argentina time
    threshold     integer     NOT NULL CHECK (threshold IN (80, 100)),
    created_at    timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, credential_id, period, threshold)
);

GRANT SELECT, INSERT ON quota_notices TO invoicing_app;
