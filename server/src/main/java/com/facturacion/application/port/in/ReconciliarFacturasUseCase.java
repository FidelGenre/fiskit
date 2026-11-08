package com.facturacion.application.port.in;

public interface ReconciliarFacturasUseCase {

    /**
     * Resuelve facturas que quedaron con resultado incierto, aunque el cliente nunca reintente: las
     * autoriza si la autoridad fiscal las tiene, o las deja PENDING si no. Es seguro ejecutarlo en
     * varias instancias a la vez.
     */
    Resumen reconciliarPendientes();

    /** @param fallidas no se pudieron consultar ahora (por ejemplo, la autoridad fiscal no responde); se reintentan después */
    record Resumen(int autorizadas, int liberadas, int fallidas) {

        public int total() {
            return autorizadas + liberadas + fallidas;
        }
    }
}
