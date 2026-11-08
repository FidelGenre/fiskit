-- =============================================================================
-- V3: dashboard users and their sessions
--
-- Users and sessions of the dashboard. Like api_keys they have no RLS because
-- login resolves the user (and its tenant) before the tenant is known.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- users: people who log into the dashboard. Today each company has a single
-- owner (OWNER); more roles are left for later.
-- -----------------------------------------------------------------------------
CREATE TABLE users (
    id              uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       uuid        NOT NULL REFERENCES tenants (id),
    email           text        NOT NULL CHECK (email = lower(email)),  -- stored normalized
    name            text        NOT NULL,
    password_hash   text        NOT NULL,                               -- Argon2id, PHC format
    role            text        NOT NULL DEFAULT 'OWNER' CHECK (role IN ('OWNER')),
    status          text        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DISABLED')),
    failed_logins   integer     NOT NULL DEFAULT 0,                     -- consecutive failed attempts
    locked_until    timestamptz,                                        -- brute-force lockout
    last_login_at   timestamptz,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX ux_users_email ON users (email);
CREATE INDEX idx_users_tenant ON users (tenant_id);

CREATE TRIGGER trg_users_updated_at
    BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- -----------------------------------------------------------------------------
-- user_sessions: dashboard sessions. The token is opaque and random; only
-- its SHA-256 is stored, so a copy of the database does not let anyone in.
-- -----------------------------------------------------------------------------
CREATE TABLE user_sessions (
    id          uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     uuid        NOT NULL REFERENCES users (id),
    token_hash  bytea       NOT NULL UNIQUE,
    created_at  timestamptz NOT NULL DEFAULT now(),
    expires_at  timestamptz NOT NULL,
    revoked_at  timestamptz
);

CREATE INDEX idx_user_sessions_user ON user_sessions (user_id);

-- -----------------------------------------------------------------------------
-- Privileges of the application role
-- -----------------------------------------------------------------------------
GRANT SELECT, INSERT, UPDATE         ON users         TO invoicing_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON user_sessions TO invoicing_app;
