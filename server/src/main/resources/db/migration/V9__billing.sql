-- =============================================================================
-- V9: paid subscriptions (Mercado Pago).
--
-- tenants.plan stays the source of truth for the quota; these tables record how
-- the company pays for it. Additive only.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- subscriptions: the company's recurring payment at the provider. One per company:
-- subscribing again replaces it.
-- -----------------------------------------------------------------------------
CREATE TABLE subscriptions (
    tenant_id              uuid        PRIMARY KEY REFERENCES tenants (id),
    provider_id            text        NOT NULL UNIQUE,   -- Mercado Pago preapproval id
    plan                   text        NOT NULL CHECK (plan IN ('STARTER', 'PRO')),
    status                 text        NOT NULL
                           CHECK (status IN ('PENDING', 'ACTIVE', 'CANCELLED')),
    payer_email            text        NOT NULL,
    current_period_end     timestamptz,                   -- next charge date
    -- Downgrade or cancellation that takes effect when the paid period ends
    plan_at_period_end     text        CHECK (plan_at_period_end IN ('FREE', 'STARTER', 'PRO')),
    created_at             timestamptz NOT NULL DEFAULT now(),
    updated_at             timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_subscriptions_period_end
    ON subscriptions (current_period_end)
    WHERE plan_at_period_end IS NOT NULL;

CREATE TRIGGER trg_subscriptions_updated_at
    BEFORE UPDATE ON subscriptions
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- -----------------------------------------------------------------------------
-- billing_payments: each payment the provider confirmed, once. The primary key
-- makes a repeated notification a no-op.
-- -----------------------------------------------------------------------------
CREATE TABLE billing_payments (
    provider_id  text          PRIMARY KEY,               -- Mercado Pago payment id
    tenant_id    uuid          NOT NULL REFERENCES tenants (id),
    kind         text          NOT NULL CHECK (kind IN ('UPGRADE', 'RECURRING')),
    plan         text          NOT NULL,
    amount       numeric(15,2) NOT NULL,
    status       text          NOT NULL,
    created_at   timestamptz   NOT NULL DEFAULT now()
);

CREATE INDEX idx_billing_payments_tenant ON billing_payments (tenant_id, created_at DESC);

GRANT SELECT, INSERT, UPDATE ON subscriptions TO invoicing_app;
GRANT SELECT, INSERT         ON billing_payments TO invoicing_app;
