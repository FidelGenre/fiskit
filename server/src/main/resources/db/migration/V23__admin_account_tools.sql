-- =============================================================================
-- V23: admin tools to remove companies, and plans granted until a date.
--
-- Removing a company has two outcomes:
--   * purge_company: the company never issued a live voucher and never paid. Everything it has is
--     deleted, sandbox invoices and their logs included.
--   * close_company: it issued live vouchers or paid. Tax and billing records must be kept, so the
--     account is closed instead: access, keys and certificate material are destroyed and the owner's
--     personal data anonymized, while invoices and payments stay.
-- Both run as the table owner (SECURITY DEFINER): the application role has no DELETE on tax data and
-- cannot rewrite logs, and these functions are the only, narrow exception.
-- =============================================================================

-- The append-only trigger lets purge_company delete the logs of the company it is purging, and nothing
-- else. Only that function sets app.purge_tenant, and the application role has no DELETE on invoice_logs.
CREATE OR REPLACE FUNCTION reject_modification() RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    IF TG_OP = 'DELETE' AND TG_TABLE_NAME = 'invoice_logs'
       AND current_setting('app.purge_tenant', true) = OLD.tenant_id::text THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION '% no permitido: % es append-only', TG_OP, TG_TABLE_NAME
        USING ERRCODE = 'restrict_violation';
END
$$;

-- The audit log outlives the companies it mentions: it keeps the name and loses the foreign key
ALTER TABLE admin_audit_log ADD COLUMN tenant_name text;
ALTER TABLE admin_audit_log DROP CONSTRAINT IF EXISTS admin_audit_log_tenant_id_fkey;

-- A plan given by hand until a date (a free month, a trial). After it, it goes back to Free unless the
-- company subscribed meanwhile.
ALTER TABLE tenants ADD COLUMN plan_granted_until timestamptz;

CREATE FUNCTION purge_company(company uuid) RETURNS void
    LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, pg_temp
AS $$
BEGIN
    PERFORM set_config('app.tenant_id', company::text, true);
    PERFORM set_config('app.purge_tenant', company::text, true);
    IF EXISTS (SELECT 1 FROM invoices WHERE tenant_id = company AND environment = 'LIVE'
                   AND status NOT IN ('REJECTED', 'FAILED'))
       OR EXISTS (SELECT 1 FROM billing_payments WHERE tenant_id = company)
       OR EXISTS (SELECT 1 FROM subscriptions WHERE tenant_id = company AND status = 'ACTIVE') THEN
        RAISE EXCEPTION 'company % has live vouchers or payments: close it instead', company
            USING ERRCODE = 'restrict_violation';
    END IF;

    DELETE FROM invoice_collections WHERE tenant_id = company;
    DELETE FROM invoice_logs WHERE tenant_id = company;
    DELETE FROM webhook_deliveries WHERE tenant_id = company;
    DELETE FROM invoices WHERE tenant_id = company;
    DELETE FROM access_tickets WHERE tenant_id = company;
    DELETE FROM wsaa_backoffs WHERE tenant_id = company;
    DELETE FROM quota_notices WHERE tenant_id = company;
    DELETE FROM credentials WHERE tenant_id = company;
    DELETE FROM credential_requests WHERE tenant_id = company;
    DELETE FROM authority_settings WHERE tenant_id = company;
    DELETE FROM issuer_profiles WHERE tenant_id = company;
    DELETE FROM notification_settings WHERE tenant_id = company;
    DELETE FROM customer_overrides WHERE tenant_id = company;
    DELETE FROM webhook_endpoints WHERE tenant_id = company;
    DELETE FROM payment_connections WHERE tenant_id = company;
    DELETE FROM overage_charges WHERE tenant_id = company;
    DELETE FROM subscriptions WHERE tenant_id = company;
    DELETE FROM api_keys WHERE tenant_id = company;
    DELETE FROM email_tokens WHERE user_id IN (SELECT id FROM users WHERE tenant_id = company);
    DELETE FROM user_sessions WHERE user_id IN (SELECT id FROM users WHERE tenant_id = company);
    DELETE FROM users WHERE tenant_id = company;
    DELETE FROM tenants WHERE id = company;
END
$$;

CREATE FUNCTION close_company(company uuid) RETURNS void
    LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, pg_temp
AS $$
BEGIN
    PERFORM set_config('app.tenant_id', company::text, true);
    IF EXISTS (SELECT 1 FROM subscriptions WHERE tenant_id = company AND status = 'ACTIVE') THEN
        RAISE EXCEPTION 'company % has an active subscription: cancel it first', company
            USING ERRCODE = 'restrict_violation';
    END IF;

    UPDATE tenants SET status = 'CLOSED', plan = 'FREE', custom_monthly_quota = NULL, plan_granted_until = NULL
    WHERE id = company;
    DELETE FROM email_tokens WHERE user_id IN (SELECT id FROM users WHERE tenant_id = company);
    DELETE FROM user_sessions WHERE user_id IN (SELECT id FROM users WHERE tenant_id = company);
    -- The email is freed, so the person can sign up again from scratch
    UPDATE users SET email = 'closed-' || id || '@closed.invalid', name = 'Closed account', status = 'DISABLED'
    WHERE tenant_id = company;
    UPDATE api_keys SET revoked_at = now() WHERE tenant_id = company AND revoked_at IS NULL;
    DELETE FROM access_tickets WHERE tenant_id = company;
    DELETE FROM wsaa_backoffs WHERE tenant_id = company;
    -- The rows stay because invoices point to them; the private key is destroyed
    UPDATE credentials
    SET status = 'REVOKED',
        private_key_ciphertext = CASE WHEN private_key_ciphertext IS NULL THEN NULL ELSE '\x'::bytea END
    WHERE tenant_id = company;
    DELETE FROM credential_requests WHERE tenant_id = company;
    DELETE FROM payment_connections WHERE tenant_id = company;
    DELETE FROM webhook_deliveries WHERE tenant_id = company AND status = 'PENDING';
    DELETE FROM webhook_endpoints WHERE tenant_id = company;
    DELETE FROM invoice_collections WHERE tenant_id = company;
END
$$;

REVOKE ALL ON FUNCTION purge_company(uuid) FROM PUBLIC;
REVOKE ALL ON FUNCTION close_company(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION purge_company(uuid) TO invoicing_app;
GRANT EXECUTE ON FUNCTION close_company(uuid) TO invoicing_app;

-- The company's page in the admin panel shows its tax profile: read-only, inside the admin transaction
CREATE POLICY platform_admin_read ON issuer_profiles
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'on');
