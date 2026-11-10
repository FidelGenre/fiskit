-- A company's Mercado Pago account, connected by OAuth: each approved payment it receives is invoiced
-- automatically, and each refund gets its credit note. Notifications arrive with the account id only,
-- so the table is looked up across companies: no Row Level Security, every dashboard query filters by
-- tenant explicitly. The tokens are encrypted with a data key wrapped by the master key, like the
-- certificates.

CREATE TABLE payment_connections (
    tenant_id                uuid        NOT NULL REFERENCES tenants (id),
    provider                 text        NOT NULL CHECK (provider IN ('MERCADOPAGO')),
    account_id               text        NOT NULL,
    environment              text        NOT NULL CHECK (environment IN ('TEST', 'LIVE')),
    access_token_ciphertext  bytea       NOT NULL,
    refresh_token_ciphertext bytea,
    wrapped_dek              bytea       NOT NULL,
    kek_id                   text        NOT NULL,
    expires_at               timestamptz,
    voucher_type             text        NOT NULL DEFAULT 'INVOICE_C' CHECK (voucher_type IN ('INVOICE_B', 'INVOICE_C')),
    vat_rate                 text        CHECK (vat_rate IN ('0', '2.5', '5', '10.5', '21', '27')),
    concept                  text        NOT NULL DEFAULT 'PRODUCTS' CHECK (concept IN ('PRODUCTS', 'SERVICES')),
    enabled                  boolean     NOT NULL DEFAULT true,
    created_at               timestamptz NOT NULL DEFAULT now(),
    updated_at               timestamptz NOT NULL DEFAULT now(),

    PRIMARY KEY (tenant_id, provider),
    UNIQUE (provider, account_id)
);

GRANT SELECT, INSERT, UPDATE, DELETE ON payment_connections TO invoicing_app;
