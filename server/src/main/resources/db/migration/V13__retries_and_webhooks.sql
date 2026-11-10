-- Automatic retries: an invoice left PENDING because ARCA was down is issued again in the background,
-- with spaced attempts, if the request had an idempotency key.
ALTER TABLE invoices
    ADD COLUMN retry_at    timestamptz,
    ADD COLUMN retry_count integer NOT NULL DEFAULT 0;

CREATE INDEX idx_invoices_retry ON invoices (retry_at) WHERE status = 'PENDING' AND retry_at IS NOT NULL;

-- -----------------------------------------------------------------------------
-- webhook_endpoints: where each company wants to hear about its invoices, one per environment.
-- -----------------------------------------------------------------------------
CREATE TABLE webhook_endpoints (
    tenant_id   uuid        NOT NULL REFERENCES tenants (id),
    environment text        NOT NULL CHECK (environment IN ('TEST', 'LIVE')),
    url         text        NOT NULL CHECK (url LIKE 'https://%' AND length(url) <= 500),
    secret      text        NOT NULL,
    enabled     boolean     NOT NULL DEFAULT true,
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now(),

    PRIMARY KEY (tenant_id, environment)
);

ALTER TABLE webhook_endpoints ENABLE ROW LEVEL SECURITY;
ALTER TABLE webhook_endpoints FORCE  ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON webhook_endpoints
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

-- -----------------------------------------------------------------------------
-- webhook_deliveries: outbox of events. The row is written in the same transaction that changes the
-- invoice, so no event is lost; a background sender delivers it with spaced retries. The URL and
-- secret are copied so the sender does not need each company's context.
-- -----------------------------------------------------------------------------
CREATE TABLE webhook_deliveries (
    id               uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id        uuid        NOT NULL REFERENCES tenants (id),
    environment      text        NOT NULL CHECK (environment IN ('TEST', 'LIVE')),
    event_type       text        NOT NULL,
    invoice_id       uuid,
    url              text        NOT NULL,
    secret           text        NOT NULL,
    payload          text        NOT NULL,
    status           text        NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'DELIVERED', 'FAILED')),
    attempts         integer     NOT NULL DEFAULT 0,
    next_attempt_at  timestamptz NOT NULL DEFAULT now(),
    last_status_code integer,
    last_error       text,
    created_at       timestamptz NOT NULL DEFAULT now(),
    delivered_at     timestamptz
);

CREATE INDEX idx_webhook_deliveries_pending ON webhook_deliveries (next_attempt_at) WHERE status = 'PENDING';
CREATE INDEX idx_webhook_deliveries_tenant ON webhook_deliveries (tenant_id, environment, created_at DESC);

GRANT SELECT, INSERT, UPDATE, DELETE ON webhook_endpoints, webhook_deliveries TO invoicing_app;
