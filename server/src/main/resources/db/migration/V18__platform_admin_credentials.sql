-- The admin panel warns about certificates about to expire across companies: like invoices, the
-- read-only admin transaction (app.platform_admin) may read credentials. It never sees the material:
-- it is encrypted with each row's data key.
CREATE POLICY platform_admin_read ON credentials
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'on');
