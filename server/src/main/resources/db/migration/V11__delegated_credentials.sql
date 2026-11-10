-- =============================================================================
-- V11: credentials by delegation.
--
-- A DELEGATED credential has no certificate of its own: the company authorized
-- the platform's CUIT in ARCA, and the platform signs with its own certificate
-- on the company's behalf. The row keeps the company's CUIT, so invoices still
-- point to a credential of their tenant.
-- =============================================================================

ALTER TABLE credentials
    ADD COLUMN kind text NOT NULL DEFAULT 'CERTIFICATE'
        CHECK (kind IN ('CERTIFICATE', 'DELEGATED'));

ALTER TABLE credentials ALTER COLUMN certificate_ciphertext DROP NOT NULL;
ALTER TABLE credentials ALTER COLUMN private_key_ciphertext DROP NOT NULL;
ALTER TABLE credentials ALTER COLUMN certificate_sha256 DROP NOT NULL;
-- A delegation has no certificate, so it has no validity dates
ALTER TABLE credentials ALTER COLUMN valid_from DROP NOT NULL;
ALTER TABLE credentials ALTER COLUMN valid_until DROP NOT NULL;

ALTER TABLE credentials ADD CONSTRAINT credentials_material_check CHECK (
    kind = 'DELEGATED'
    OR (certificate_ciphertext IS NOT NULL AND private_key_ciphertext IS NOT NULL
        AND certificate_sha256 IS NOT NULL AND valid_from IS NOT NULL AND valid_until IS NOT NULL)
);
