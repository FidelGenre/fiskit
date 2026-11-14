-- V23 pinned purge_company and close_company to the public schema, but production keeps its tables in
-- another one: pin them to the schema the migrations run in instead.
DO $$
BEGIN
    EXECUTE format('ALTER FUNCTION purge_company(uuid) SET search_path = %I, pg_temp', current_schema());
    EXECUTE format('ALTER FUNCTION close_company(uuid) SET search_path = %I, pg_temp', current_schema());
END
$$;
