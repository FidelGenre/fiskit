package com.facturacion.infrastructure.persistence.adapter;

import com.facturacion.application.port.out.ContadorUsoPort;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Contadores en rate_limit_counters (tabla UNLOGGED). / Counters in an UNLOGGED table. */
@Repository
public class ContadorUsoJdbcRepository implements ContadorUsoPort {

    private final JdbcClient jdbc;

    public ContadorUsoJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public int registrar(String clave, Instant inicioVentana) {
        // Un solo upsert atómico: dos pedidos simultáneos nunca leen el mismo valor
        // A single atomic upsert: two concurrent requests never read the same value
        return jdbc.sql("""
                        INSERT INTO rate_limit_counters (bucket, window_start, hits)
                        VALUES (:clave, :inicio, 1)
                        ON CONFLICT (bucket, window_start)
                        DO UPDATE SET hits = rate_limit_counters.hits + 1
                        RETURNING hits
                        """)
                .param("clave", clave)
                .param("inicio", inicioVentana.atOffset(ZoneOffset.UTC))
                .query(Integer.class)
                .single();
    }

    @Override
    public void borrarAnteriores(Instant antesDe) {
        jdbc.sql("DELETE FROM rate_limit_counters WHERE window_start < :antes")
                .param("antes", antesDe.atOffset(ZoneOffset.UTC))
                .update();
    }
}
