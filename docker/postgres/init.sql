-- Roles for local development. Flyway migrates as facturacion_owner (owner of the tables);
-- the application connects as facturacion_login, subject to Row Level Security.
CREATE ROLE facturacion_app NOLOGIN NOSUPERUSER NOBYPASSRLS;
CREATE ROLE facturacion_login LOGIN PASSWORD 'local_app_password' NOSUPERUSER NOBYPASSRLS IN ROLE facturacion_app;
