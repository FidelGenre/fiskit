package com.invoicing.application.port.in;

public interface ReconcileInvoicesUseCase {

    /**
     * Resuelve facturas que quedaron con resultado incierto, aunque el cliente nunca reintente: las
     * autoriza si la autoridad fiscal las tiene, o las deja PENDING si no. Es seguro ejecutarlo en
     * varias instancias a la vez.
     */
    Summary reconcilePending();

    /** @param fallidas no se pudieron consultar ahora (por ejemplo, la autoridad fiscal no responde); se reintentan después */
    record Summary(int authorized, int released, int failed) {

        public int total() {
            return authorized + released + failed;
        }
    }
}
