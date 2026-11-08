package com.facturacion.infrastructure.config;

import com.facturacion.application.port.in.LimitarUsoUseCase;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Tareas de limpieza periódicas. Son idempotentes: si corren en varios servidores a la vez, no pasa
 * nada.
 *
 * <p>Periodic cleanup tasks. They are idempotent, so running on several servers at once is harmless.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class MantenimientoProgramado {

    private final LimitarUsoUseCase limites;

    public MantenimientoProgramado(LimitarUsoUseCase limites) {
        this.limites = limites;
    }

    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT10M")
    void limpiarContadores() {
        limites.limpiar();
    }
}
