-- =============================================================================
-- V3: usuarios del dashboard y sus sesiones
--
-- Igual que api_keys, estas tablas no tienen RLS: el login resuelve el usuario
-- (y con él el tenant) antes de conocerlo. Cada consulta del dashboard que las
-- usa filtra por usuario o por tenant de forma explícita.
--
-- Users and sessions of the dashboard. Like api_keys they have no RLS because
-- login resolves the user (and its tenant) before the tenant is known.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- users: personas que entran al dashboard. Hoy cada empresa tiene un único
-- dueño (OWNER); los roles adicionales quedan para más adelante.
-- -----------------------------------------------------------------------------
CREATE TABLE users (
    id              uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       uuid        NOT NULL REFERENCES tenants (id),
    email           text        NOT NULL CHECK (email = lower(email)),  -- se guarda normalizado
    name            text        NOT NULL,
    password_hash   text        NOT NULL,                               -- Argon2id, formato PHC
    role            text        NOT NULL DEFAULT 'OWNER' CHECK (role IN ('OWNER')),
    status          text        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DISABLED')),
    failed_logins   integer     NOT NULL DEFAULT 0,                     -- intentos fallidos seguidos
    locked_until    timestamptz,                                        -- bloqueo por fuerza bruta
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
-- user_sessions: sesiones del dashboard. El token es opaco y aleatorio; solo
-- se guarda su SHA-256, así una copia de la base no permite entrar.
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
-- Permisos del rol de la aplicación
-- -----------------------------------------------------------------------------
GRANT SELECT, INSERT, UPDATE         ON users         TO facturacion_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON user_sessions TO facturacion_app;
