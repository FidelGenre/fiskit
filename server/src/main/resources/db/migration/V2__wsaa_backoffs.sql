-- =============================================================================
-- V2: espera obligatoria entre pedidos fallidos a WSAA
--
-- La especificacion de WSAA exige no pedir un TA durante 60 segundos tras
-- wsaa.* o wsn.unavailable, y no volver a pedirlo tras cualquier otro error
-- hasta corregir la causa. Se persiste para que valga en todas las instancias.
-- =============================================================================
CREATE TABLE wsaa_backoffs (
    credential_id uuid        NOT NULL,
    service       text        NOT NULL,
    tenant_id     uuid        NOT NULL,
    blocked_until timestamptz NOT NULL,
    reason        text        NOT NULL,
    error_code    text,
    updated_at    timestamptz NOT NULL DEFAULT now(),

    PRIMARY KEY (credential_id, service),
    FOREIGN KEY (tenant_id, credential_id) REFERENCES credentials (tenant_id, id)
);

CREATE INDEX idx_wsaa_backoffs_tenant_credential
    ON wsaa_backoffs (tenant_id, credential_id);

CREATE TRIGGER trg_wsaa_backoffs_updated_at
    BEFORE UPDATE ON wsaa_backoffs
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

ALTER TABLE wsaa_backoffs ENABLE ROW LEVEL SECURITY;
ALTER TABLE wsaa_backoffs FORCE  ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON wsaa_backoffs
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

GRANT SELECT, INSERT, UPDATE, DELETE ON wsaa_backoffs TO facturacion_app;
