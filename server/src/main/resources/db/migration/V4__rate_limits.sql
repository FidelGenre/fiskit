-- =============================================================================
-- V4: contadores de límites de uso (rate limiting)
--
-- Ventana fija: una fila por clave y ventana, incrementada con un único upsert
-- atómico. Al estar en la base, el límite vale aunque haya varios servidores.
--
-- UNLOGGED: no escribe WAL, así cada incremento es más barato. Si PostgreSQL se
-- cae, la tabla se vacía; para contadores de pocos minutos eso es aceptable.
-- Sin RLS: el límite del login se aplica antes de conocer el tenant.
--
-- Fixed-window rate-limit counters, one row per key and window, incremented with
-- a single atomic upsert. UNLOGGED skips WAL; a crash empties the table, which
-- is acceptable for counters that live a few minutes.
-- =============================================================================
CREATE UNLOGGED TABLE rate_limit_counters (
    bucket       text        NOT NULL,   -- ej. api:<tenant>:LIVE o login:<hash de la IP>
    window_start timestamptz NOT NULL,
    hits         integer     NOT NULL,

    PRIMARY KEY (bucket, window_start)
);

-- Para la limpieza periódica de ventanas viejas
CREATE INDEX idx_rate_limit_counters_window ON rate_limit_counters (window_start);

GRANT SELECT, INSERT, UPDATE, DELETE ON rate_limit_counters TO facturacion_app;
