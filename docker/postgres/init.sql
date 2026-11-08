-- Roles para desarrollo local. Flyway migra como facturacion_owner (dueño de las tablas);
-- la aplicación se conecta como facturacion_login, sujeto a Row Level Security.
CREATE ROLE facturacion_app NOLOGIN NOSUPERUSER NOBYPASSRLS;
CREATE ROLE facturacion_login LOGIN PASSWORD 'local_app_password' NOSUPERUSER NOBYPASSRLS IN ROLE facturacion_app;
