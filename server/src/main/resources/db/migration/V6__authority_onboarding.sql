-- =============================================================================
-- V6: asistente de conexión con la autoridad fiscal
-- =============================================================================

-- -----------------------------------------------------------------------------
-- credential_requests: clave privada generada por nosotros mientras la empresa
-- tramita el certificado. Cuando sube el certificado se usa esta clave y la fila
-- se borra. Mismo cifrado de sobre que credentials.
-- -----------------------------------------------------------------------------
CREATE TABLE credential_requests (
    id                     uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id              uuid        NOT NULL REFERENCES tenants (id),
    environment            text        NOT NULL CHECK (environment IN ('TEST', 'LIVE')),
    cuit_ciphertext        bytea       NOT NULL,
    cuit_hash              bytea       NOT NULL,
    alias                  text        NOT NULL,
    private_key_ciphertext bytea       NOT NULL,
    wrapped_dek            bytea       NOT NULL,
    kek_id                 text        NOT NULL,
    created_at             timestamptz NOT NULL DEFAULT now(),
    expires_at             timestamptz NOT NULL,

    UNIQUE (tenant_id, environment, cuit_hash)
);

-- -----------------------------------------------------------------------------
-- authority_settings: valores por defecto de cada empresa y ambiente
-- -----------------------------------------------------------------------------
CREATE TABLE authority_settings (
    tenant_id              uuid        NOT NULL REFERENCES tenants (id),
    environment            text        NOT NULL CHECK (environment IN ('TEST', 'LIVE')),
    default_point_of_sale  integer     CHECK (default_point_of_sale BETWEEN 1 AND 99999),
    updated_at             timestamptz NOT NULL DEFAULT now(),

    PRIMARY KEY (tenant_id, environment)
);

ALTER TABLE credential_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE credential_requests FORCE  ROW LEVEL SECURITY;
ALTER TABLE authority_settings  ENABLE ROW LEVEL SECURITY;
ALTER TABLE authority_settings  FORCE  ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON credential_requests
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());
CREATE POLICY tenant_isolation ON authority_settings
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

GRANT SELECT, INSERT, UPDATE, DELETE ON credential_requests, authority_settings TO facturacion_app;
