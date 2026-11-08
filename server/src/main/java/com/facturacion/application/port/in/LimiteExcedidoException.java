package com.facturacion.application.port.in;

import java.time.Duration;

/**
 * Se superó un límite de uso. / A rate limit was exceeded.
 */
public class LimiteExcedidoException extends RuntimeException {

    private final Duration reintentarEn;

    public LimiteExcedidoException(Duration reintentarEn) {
        super("Demasiados pedidos. Probá de nuevo en " + segundosLegibles(reintentarEn) + ".");
        this.reintentarEn = reintentarEn;
    }

    public Duration reintentarEn() {
        return reintentarEn;
    }

    private static String segundosLegibles(Duration duracion) {
        long segundos = Math.max(1, duracion.toSeconds());
        return segundos < 120 ? segundos + " segundos" : Math.ceilDiv(segundos, 60) + " minutos";
    }
}
