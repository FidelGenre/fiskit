-- =============================================================================
-- V5: email verification, password reset, email outbox and
-- platform administration.
--
-- Everything is additive, so the previous app version keeps working during a
-- rolling deploy.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- Verified email. Accounts created before this version count as verified so
-- nobody is locked out.
-- -----------------------------------------------------------------------------
ALTER TABLE users ADD COLUMN email_verified_at timestamptz;
UPDATE users SET email_verified_at = created_at;

-- -----------------------------------------------------------------------------
-- email_tokens: single-use links sent by email (verify the email, reset the
-- password). Like sessions, only the token's SHA-256 is stored.
-- -----------------------------------------------------------------------------
CREATE TABLE email_tokens (
    id          uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     uuid        NOT NULL REFERENCES users (id),
    purpose     text        NOT NULL CHECK (purpose IN ('VERIFY_EMAIL', 'RESET_PASSWORD')),
    token_hash  bytea       NOT NULL UNIQUE,
    expires_at  timestamptz NOT NULL,
    used_at     timestamptz,
    created_at  timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_email_tokens_user ON email_tokens (user_id, purpose);

-- -----------------------------------------------------------------------------
-- email_outbox: emails are stored first and sent later with retries, so a provider
-- outage or a restart during a deploy does not lose them. Once sent, the content is
-- deleted, since it may contain single-use links.
-- -----------------------------------------------------------------------------
CREATE TABLE email_outbox (
    id              uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient       text        NOT NULL,
    subject         text        NOT NULL,
    body_text       text,
    body_html       text,
    status          text        NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    attempts        integer     NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    last_error      text,
    provider_id     text,                    -- id returned by the provider (Resend)
    created_at      timestamptz NOT NULL DEFAULT now(),
    sent_at         timestamptz
);

CREATE INDEX idx_email_outbox_pending ON email_outbox (next_attempt_at) WHERE status = 'PENDING';

-- -----------------------------------------------------------------------------
-- platform_admins: people who run the platform (they belong to no company).
-- They are not created from the public sign-up: only through configuration.
-- -----------------------------------------------------------------------------
CREATE TABLE platform_admins (
    id              uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    email           text        NOT NULL UNIQUE CHECK (email = lower(email)),
    name            text        NOT NULL,
    password_hash   text        NOT NULL,                               -- Argon2id, PHC format
    status          text        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DISABLED')),
    failed_logins   integer     NOT NULL DEFAULT 0,
    locked_until    timestamptz,
    last_login_at   timestamptz,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TRIGGER trg_platform_admins_updated_at
    BEFORE UPDATE ON platform_admins
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- Sessions separate from the companies' ones: an admin token does not work as
-- a company session, nor the other way around.
CREATE TABLE admin_sessions (
    id          uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_id    uuid        NOT NULL REFERENCES platform_admins (id),
    token_hash  bytea       NOT NULL UNIQUE,
    created_at  timestamptz NOT NULL DEFAULT now(),
    expires_at  timestamptz NOT NULL,
    revoked_at  timestamptz
);

CREATE INDEX idx_admin_sessions_admin ON admin_sessions (admin_id);

-- -----------------------------------------------------------------------------
-- admin_audit_log: what each admin did and when. Append-only, never modified
-- (same trigger as invoice_logs).
-- -----------------------------------------------------------------------------
CREATE TABLE admin_audit_log (
    id          bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    admin_id    uuid        NOT NULL REFERENCES platform_admins (id),
    action      text        NOT NULL,       -- e.g. LOGIN, SUSPEND_COMPANY, REACTIVATE_COMPANY
    tenant_id   uuid        REFERENCES tenants (id),
    details     text,                       -- e.g. the reason for a suspension
    created_at  timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_admin_audit_log_created ON admin_audit_log (created_at DESC);

CREATE TRIGGER trg_admin_audit_log_append_only
    BEFORE UPDATE OR DELETE ON admin_audit_log
    FOR EACH ROW EXECUTE FUNCTION reject_modification();

-- -----------------------------------------------------------------------------
-- Lets the admin panel READ invoices across companies, only inside a
-- transaction that set app.platform_admin.
-- -----------------------------------------------------------------------------
CREATE POLICY platform_admin_read ON invoices
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'on');

-- -----------------------------------------------------------------------------
-- Privileges of the application role
-- -----------------------------------------------------------------------------
GRANT SELECT, INSERT, UPDATE, DELETE ON email_tokens, email_outbox, admin_sessions TO invoicing_app;
GRANT SELECT, INSERT, UPDATE         ON platform_admins TO invoicing_app;
GRANT SELECT, INSERT                 ON admin_audit_log TO invoicing_app;
