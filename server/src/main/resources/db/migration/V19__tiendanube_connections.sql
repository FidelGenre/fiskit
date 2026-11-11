-- A company's Tiendanube store, connected by OAuth: each paid order is invoiced automatically and each
-- refunded or voided order gets its credit note. Same table and encryption as Mercado Pago; account_id
-- is the store id, and the access token does not expire, so there is no refresh token.
ALTER TABLE payment_connections DROP CONSTRAINT payment_connections_provider_check;
ALTER TABLE payment_connections ADD CONSTRAINT payment_connections_provider_check
    CHECK (provider IN ('MERCADOPAGO', 'TIENDANUBE'));
