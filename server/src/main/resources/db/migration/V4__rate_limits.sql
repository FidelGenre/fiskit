-- =============================================================================
-- V4: rate-limit counters
--
-- No RLS: the login limit applies before the tenant is known.
--
-- Fixed-window rate-limit counters, one row per key and window, incremented with
-- a single atomic upsert. UNLOGGED skips WAL; a crash empties the table, which
-- is acceptable for counters that live a few minutes.
-- =============================================================================
CREATE UNLOGGED TABLE rate_limit_counters (
    bucket       text        NOT NULL,   -- e.g. api:<tenant>:LIVE or login:<hash of the IP>
    window_start timestamptz NOT NULL,
    hits         integer     NOT NULL,

    PRIMARY KEY (bucket, window_start)
);

-- For the periodic cleanup of old windows
CREATE INDEX idx_rate_limit_counters_window ON rate_limit_counters (window_start);

GRANT SELECT, INSERT, UPDATE, DELETE ON rate_limit_counters TO invoicing_app;
