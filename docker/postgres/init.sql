-- Roles for local development. Flyway migrates as invoicing_owner (owner of the tables);
-- the application connects as invoicing_login, subject to Row Level Security.
CREATE ROLE invoicing_app NOLOGIN NOSUPERUSER NOBYPASSRLS;
CREATE ROLE invoicing_login LOGIN PASSWORD 'local_app_password' NOSUPERUSER NOBYPASSRLS IN ROLE invoicing_app;
