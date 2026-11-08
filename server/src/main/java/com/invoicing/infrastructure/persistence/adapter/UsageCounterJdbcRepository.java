package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.UsageCounterPort;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Contadores en rate_limit_counters (tabla UNLOGGED). / Counters in an UNLOGGED table. */
@Repository
public class UsageCounterJdbcRepository implements UsageCounterPort {

    private final JdbcClient jdbc;

    public UsageCounterJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public int register(String key, Instant windowStart) {
        // Un solo upsert atómico: dos pedidos simultáneos nunca leen el mismo valor
        // A single atomic upsert: two concurrent requests never read the same value
        return jdbc.sql("""
                        INSERT INTO rate_limit_counters (bucket, window_start, hits)
                        VALUES (:key, :start, 1)
                        ON CONFLICT (bucket, window_start)
                        DO UPDATE SET hits = rate_limit_counters.hits + 1
                        RETURNING hits
                        """)
                .param("key", key)
                .param("start", windowStart.atOffset(ZoneOffset.UTC))
                .query(Integer.class)
                .single();
    }

    @Override
    public void deletePrevious(Instant before) {
        jdbc.sql("DELETE FROM rate_limit_counters WHERE window_start < :before")
                .param("before", before.atOffset(ZoneOffset.UTC))
                .update();
    }
}
