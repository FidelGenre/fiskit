package com.invoicing.infrastructure.config;

import com.invoicing.application.port.in.RateLimitUseCase;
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
public class ScheduledMaintenance {

    private final RateLimitUseCase limits;

    public ScheduledMaintenance(RateLimitUseCase limits) {
        this.limits = limits;
    }

    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT10M")
    void cleanCounters() {
        limits.clean();
    }
}
