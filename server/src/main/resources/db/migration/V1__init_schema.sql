-- =============================================================================
-- V1: initial multi-tenant schema (PostgreSQL 13+, tested on 18)
--
-- Roles:
--   * Flyway runs as the role that owns the tables.
--   * The application connects as a user that is a member of invoicing_app. That user
--     cannot be a superuser, own the tables or have BYPASSRLS.
--
-- Isolation: in every transaction the application runs
--   SELECT set_config('app.tenant_id', '<uuid>', true);
-- Without that value, tables with RLS return no rows and accept no writes.
-- =============================================================================

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'invoicing_app') THEN
        CREATE ROLE invoicing_app NOLOGIN NOSUPERUSER NOBYPASSRLS;
    END IF;
END
$$;

-- -----------------------------------------------------------------------------
-- Helper functions
-- -----------------------------------------------------------------------------

-- NULLIF is needed: when a transaction with a local set_config ends, the
-- variable is left as '' (not NULL) and a direct cast to uuid would fail.
CREATE FUNCTION current_tenant_id() RETURNS uuid
    LANGUAGE sql STABLE
AS $$
    SELECT NULLIF(current_setting('app.tenant_id', true), '')::uuid
$$;

CREATE FUNCTION set_updated_at() RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END
$$;

CREATE FUNCTION reject_modification() RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION '% no permitido: % es append-only', TG_OP, TG_TABLE_NAME
        USING ERRCODE = 'restrict_violation';
END
$$;

-- -----------------------------------------------------------------------------
-- tenants: companies registered in the SaaS
-- -----------------------------------------------------------------------------
CREATE TABLE tenants (
    id            uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    legal_name    text        NOT NULL,
    contact_email text        NOT NULL,
    status        text        NOT NULL DEFAULT 'ACTIVE'
                  CHECK (status IN ('ACTIVE', 'SUSPENDED', 'CLOSED')),
    created_at    timestamptz NOT NULL DEFAULT now(),
    updated_at    timestamptz NOT NULL DEFAULT now()
);

CREATE TRIGGER trg_tenants_updated_at
    BEFORE UPDATE ON tenants
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- -----------------------------------------------------------------------------
-- api_keys: credentials to use the API
-- Only the hash is stored; the full key is shown only once, when it is created.
-- No RLS: the key must be resolved before the tenant is known.
-- -----------------------------------------------------------------------------
CREATE TABLE api_keys (
    id           uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id    uuid        NOT NULL REFERENCES tenants (id),
    name         text        NOT NULL,
    environment  text        NOT NULL CHECK (environment IN ('TEST', 'LIVE')),
    key_prefix   text        NOT NULL,          -- visible in the dashboard, e.g. sk_live_a1b2
    key_hash     bytea       NOT NULL UNIQUE,   -- SHA-256 of a random 256-bit key
    last_used_at timestamptz,
    expires_at   timestamptz,
    revoked_at   timestamptz,
    created_at   timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_api_keys_tenant ON api_keys (tenant_id);

-- -----------------------------------------------------------------------------
-- credentials: CUIT, certificate and private key of each tenant
--
-- Envelope encryption: each row has its own DEK (AES-256-GCM), stored
-- wrapped by a KEK outside the database (KMS).
-- Format of each *_ciphertext: nonce (12 bytes) || ciphertext || tag (16 bytes).
-- -----------------------------------------------------------------------------
CREATE TABLE credentials (
    id                     uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id              uuid        NOT NULL REFERENCES tenants (id),
    environment            text        NOT NULL CHECK (environment IN ('TEST', 'LIVE')),

    cuit_ciphertext        bytea       NOT NULL,
    -- HMAC-SHA256 with a secret key. A plain hash is not enough: CUITs are
    -- few and could be brute-forced.
    cuit_hash              bytea       NOT NULL,
    certificate_ciphertext bytea       NOT NULL,
    private_key_ciphertext bytea       NOT NULL,

    wrapped_dek            bytea       NOT NULL,
    kek_id                 text        NOT NULL,   -- allows rotating the KEK

    -- Non-secret metadata: avoids decrypting to warn about expirations
    certificate_sha256     bytea       NOT NULL,
    valid_from             timestamptz NOT NULL,
    valid_until            timestamptz NOT NULL,

    status                 text        NOT NULL DEFAULT 'ACTIVE'
                           CHECK (status IN ('ACTIVE', 'REPLACED', 'REVOKED')),
    created_at             timestamptz NOT NULL DEFAULT now(),
    updated_at             timestamptz NOT NULL DEFAULT now(),

    CHECK (valid_until > valid_from),
    -- Targets of the child tables' composite foreign keys
    UNIQUE (tenant_id, id),
    UNIQUE (tenant_id, id, environment, cuit_hash)
);

-- A single active certificate per CUIT and environment; rotating it leaves the previous one REPLACED
CREATE UNIQUE INDEX uq_credentials_active
    ON credentials (tenant_id, environment, cuit_hash)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_credentials_expiring
    ON credentials (valid_until)
    WHERE status = 'ACTIVE';

CREATE TRIGGER trg_credentials_updated_at
    BEFORE UPDATE ON credentials
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- -----------------------------------------------------------------------------
-- access_tickets: WSAA access ticket (TA), shared between instances
-- Token and Sign are encrypted with the DEK of the related credential.
-- -----------------------------------------------------------------------------
CREATE TABLE access_tickets (
    id                uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         uuid        NOT NULL,
    credential_id     uuid        NOT NULL,
    service           text        NOT NULL,   -- e.g. wsfe
    token_ciphertext  bytea       NOT NULL,
    sign_ciphertext   bytea       NOT NULL,
    generated_at      timestamptz NOT NULL,
    expires_at        timestamptz NOT NULL,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now(),

    CHECK (expires_at > generated_at),
    UNIQUE (credential_id, service),
    FOREIGN KEY (tenant_id, credential_id) REFERENCES credentials (tenant_id, id)
);

CREATE INDEX idx_access_tickets_tenant_credential
    ON access_tickets (tenant_id, credential_id);

CREATE TRIGGER trg_access_tickets_updated_at
    BEFORE UPDATE ON access_tickets
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- -----------------------------------------------------------------------------
-- invoices: current state of each voucher (what GET /v1/invoices/{id} returns)
--
-- Data that is queried or constrained is in columns. The voucher detail
-- (VAT rates, other taxes, associated vouchers, service dates) goes in
-- request_payload.
--
-- RECONCILING: the tax authority did not respond and it is unknown whether it issued the voucher. It
-- must be checked with FECompConsultar before retrying, so it is not issued twice.
-- -----------------------------------------------------------------------------
CREATE TABLE invoices (
    id                        uuid          PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id                 uuid          NOT NULL,
    credential_id             uuid          NOT NULL,
    environment               text          NOT NULL CHECK (environment IN ('TEST', 'LIVE')),
    issuer_cuit_hash          bytea         NOT NULL,

    -- Idempotency-Key header, as in Stripe. request_hash detects the same
    -- key reused with a different body.
    idempotency_key           text,
    request_hash              bytea         NOT NULL,

    status                    text          NOT NULL DEFAULT 'PENDING'
                              CHECK (status IN ('PENDING', 'PROCESSING', 'AUTHORIZED',
                                                'REJECTED', 'RECONCILING', 'FAILED')),

    point_of_sale             integer       NOT NULL CHECK (point_of_sale BETWEEN 1 AND 99999),
    voucher_type              smallint      NOT NULL,
    voucher_number            bigint        CHECK (voucher_number > 0),  -- assigned by the WSFE flow
    voucher_date              date          NOT NULL,
    concept                   smallint      NOT NULL CHECK (concept IN (1, 2, 3)),
    receiver_doc_type         smallint      NOT NULL,
    receiver_doc_number       bigint        NOT NULL CHECK (receiver_doc_number >= 0),
    receiver_vat_condition_id smallint      NOT NULL,  -- CondicionIVAReceptorId (RG 5616)
    currency_id               char(3)       NOT NULL DEFAULT 'PES',
    exchange_rate             numeric(19,6) NOT NULL DEFAULT 1 CHECK (exchange_rate > 0),
    total_amount              numeric(15,2) NOT NULL CHECK (total_amount >= 0),

    request_payload           jsonb         NOT NULL,

    cae                       char(14)      CHECK (cae ~ '^[0-9]{14}$'),
    cae_due_date              date,
    authority_result               char(1)       CHECK (authority_result IN ('A', 'R', 'P')),
    authority_errors               jsonb,
    authority_observations         jsonb,

    created_at                timestamptz   NOT NULL DEFAULT now(),
    updated_at                timestamptz   NOT NULL DEFAULT now(),

    CONSTRAINT ck_invoices_authorized_has_cae CHECK (
        status <> 'AUTHORIZED'
        OR (cae IS NOT NULL AND cae_due_date IS NOT NULL AND voucher_number IS NOT NULL)
    ),
    UNIQUE (tenant_id, id),
    UNIQUE (tenant_id, environment, idempotency_key),
    -- A voucher is never repeated for the same issuer CUIT
    UNIQUE (tenant_id, environment, issuer_cuit_hash, point_of_sale, voucher_type, voucher_number),
    -- The credential must belong to the same tenant, environment and CUIT as the voucher
    FOREIGN KEY (tenant_id, credential_id, environment, issuer_cuit_hash)
        REFERENCES credentials (tenant_id, id, environment, cuit_hash)
);

CREATE INDEX idx_invoices_tenant_created ON invoices (tenant_id, created_at DESC);

CREATE INDEX idx_invoices_unfinished
    ON invoices (tenant_id, updated_at)
    WHERE status IN ('PENDING', 'PROCESSING', 'RECONCILING');

CREATE TRIGGER trg_invoices_updated_at
    BEFORE UPDATE ON invoices
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- -----------------------------------------------------------------------------
-- invoice_logs: transactional history, append-only
-- details must never include Token, Sign or key material.
-- -----------------------------------------------------------------------------
CREATE TABLE invoice_logs (
    id              bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tenant_id       uuid        NOT NULL,
    invoice_id      uuid        NOT NULL,
    event_type      text        NOT NULL,   -- e.g. STATUS_CHANGED, AUTHORITY_CALL
    previous_status text,
    new_status      text,
    authority_operation  text,                   -- e.g. FECAESolicitar
    error_code      text,
    error_message   text,
    duration_ms     integer     CHECK (duration_ms >= 0),
    trace_id        text,
    details         jsonb,
    created_at      timestamptz NOT NULL DEFAULT now(),

    FOREIGN KEY (tenant_id, invoice_id) REFERENCES invoices (tenant_id, id)
);

CREATE INDEX idx_invoice_logs_invoice ON invoice_logs (tenant_id, invoice_id, id);

CREATE TRIGGER trg_invoice_logs_append_only
    BEFORE UPDATE OR DELETE ON invoice_logs
    FOR EACH ROW EXECUTE FUNCTION reject_modification();

-- -----------------------------------------------------------------------------
-- Row Level Security
-- FORCE also applies it to the table owner.
-- -----------------------------------------------------------------------------
ALTER TABLE credentials    ENABLE ROW LEVEL SECURITY;
ALTER TABLE credentials    FORCE  ROW LEVEL SECURITY;
ALTER TABLE access_tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE access_tickets FORCE  ROW LEVEL SECURITY;
ALTER TABLE invoices            ENABLE ROW LEVEL SECURITY;
ALTER TABLE invoices            FORCE  ROW LEVEL SECURITY;
ALTER TABLE invoice_logs        ENABLE ROW LEVEL SECURITY;
ALTER TABLE invoice_logs        FORCE  ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON credentials
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());
CREATE POLICY tenant_isolation ON access_tickets
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());
CREATE POLICY tenant_isolation ON invoices
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());
CREATE POLICY tenant_isolation ON invoice_logs
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

-- -----------------------------------------------------------------------------
-- Minimal privileges: the application cannot delete tax data or rewrite logs
-- -----------------------------------------------------------------------------
GRANT SELECT, INSERT, UPDATE         ON tenants, api_keys, credentials, invoices TO invoicing_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON access_tickets TO invoicing_app;
GRANT SELECT, INSERT                 ON invoice_logs TO invoicing_app;
