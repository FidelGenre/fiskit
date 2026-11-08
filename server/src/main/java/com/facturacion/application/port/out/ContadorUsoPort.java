package com.facturacion.application.port.out;

import java.time.Instant;

/**
 * Contadores compartidos entre servidores para limitar el uso.
 *
 * <p>Usage counters shared across servers, for rate limiting.
 */
public interface ContadorUsoPort {

    /**
     * Suma uno al contador de la clave en esa ventana, de forma atómica.
     *
     * @return el total de la ventana, incluido este pedido
     */
    int registrar(String clave, Instant inicioVentana);

    /** Borra las ventanas que empezaron antes de {@code antesDe}. */
    void borrarAnteriores(Instant antesDe);
}
