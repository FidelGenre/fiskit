-- =============================================================================
-- V5: verificación de email, recuperación de contraseña, cola de emails y
-- administración de la plataforma.
--
-- Todo es aditivo (columnas que admiten NULL y tablas nuevas): la versión
-- anterior de la aplicación sigue funcionando mientras se despliega la nueva.
--
-- Email verification, password reset, email outbox and platform administration.
-- Everything is additive, so the previous app version keeps working during a
-- rolling deploy.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- Email verificado. Las cuentas creadas antes de esta versión se dan por
-- verificadas para no bloquear a nadie.
-- -----------------------------------------------------------------------------
ALTER TABLE users ADD COLUMN email_verified_at timestamptz;
UPDATE users SET email_verified_at = created_at;

-- -----------------------------------------------------------------------------
-- email_tokens: enlaces de un solo uso que se mandan por email (verificar el
-- email, restablecer la contraseña). Como las sesiones, solo se guarda el
-- SHA-256 del token.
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
-- email_outbox: emails por enviar. Se guardan primero acá y una tarea los
-- manda después, con reintentos: si el proveedor falla o el servidor se
-- reinicia en medio de un despliegue, el email no se pierde. Al enviarse se
-- borra el contenido, que puede tener enlaces de un solo uso.
--
-- Outbox: emails are stored first and sent later with retries, so a provider
-- outage or a restart during a deploy does not lose them.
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
    provider_id     text,                    -- id que devuelve el proveedor (Resend)
    created_at      timestamptz NOT NULL DEFAULT now(),
    sent_at         timestamptz
);

CREATE INDEX idx_email_outbox_pending ON email_outbox (next_attempt_at) WHERE status = 'PENDING';

-- -----------------------------------------------------------------------------
-- platform_admins: personas que operan la plataforma (no pertenecen a ninguna
-- empresa). No se crean desde el alta pública: solo por configuración.
-- -----------------------------------------------------------------------------
CREATE TABLE platform_admins (
    id              uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    email           text        NOT NULL UNIQUE CHECK (email = lower(email)),
    name            text        NOT NULL,
    password_hash   text        NOT NULL,                               -- Argon2id, formato PHC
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

-- Sesiones aparte de las de las empresas: un token de admin no sirve como
-- sesión de empresa, ni al revés.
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
-- admin_audit_log: qué hizo cada admin y cuándo. Solo se agrega, nunca se
-- modifica (mismo trigger que invoice_logs).
-- -----------------------------------------------------------------------------
CREATE TABLE admin_audit_log (
    id          bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    admin_id    uuid        NOT NULL REFERENCES platform_admins (id),
    action      text        NOT NULL,       -- ej. LOGIN, SUSPEND_COMPANY, REACTIVATE_COMPANY
    tenant_id   uuid        REFERENCES tenants (id),
    details     text,                       -- ej. el motivo de una suspensión
    created_at  timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_admin_audit_log_created ON admin_audit_log (created_at DESC);

CREATE TRIGGER trg_admin_audit_log_append_only
    BEFORE UPDATE OR DELETE ON admin_audit_log
    FOR EACH ROW EXECUTE FUNCTION reject_modification();

-- -----------------------------------------------------------------------------
-- El panel de admin cuenta las facturas de todas las empresas. invoices tiene
-- RLS; esta política solo permite LEER, y solo dentro de una transacción que
-- activó app.platform_admin (lo hace únicamente el repositorio del admin).
--
-- Lets the admin panel READ invoices across companies, only inside a
-- transaction that set app.platform_admin.
-- -----------------------------------------------------------------------------
CREATE POLICY platform_admin_read ON invoices
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'on');

-- -----------------------------------------------------------------------------
-- Permisos del rol de la aplicación
-- -----------------------------------------------------------------------------
GRANT SELECT, INSERT, UPDATE, DELETE ON email_tokens, email_outbox, admin_sessions TO facturacion_app;
GRANT SELECT, INSERT, UPDATE         ON platform_admins TO facturacion_app;
GRANT SELECT, INSERT                 ON admin_audit_log TO facturacion_app;
