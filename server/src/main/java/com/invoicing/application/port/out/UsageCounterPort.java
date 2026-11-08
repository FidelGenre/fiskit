package com.invoicing.application.port.out;

import java.time.Instant;

/**
 * Contadores compartidos entre servidores para limitar el uso.
 *
 * <p>Usage counters shared across servers, for rate limiting.
 */
public interface UsageCounterPort {

    /**
     * Suma uno al contador de la clave en esa ventana, de forma atómica.
     *
     * @return el total de la ventana, incluido este pedido
     */
    int register(String key, Instant windowStart);

    /** Borra las ventanas que empezaron antes de {@code antesDe}. */
    void deletePrevious(Instant before);
}
