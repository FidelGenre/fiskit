package com.invoicing.domain.invoice;

/** Estados de la columna invoices.status. */
public enum InvoiceStatus {
    /** Registrada; todavía no se envió nada a la autoridad fiscal. */
    PENDING,
    /** Tiene número asignado y se está enviando a la autoridad fiscal. */
    PROCESSING,
    AUTHORIZED,
    REJECTED,
    /** No se sabe si la autoridad fiscal la autorizó; se resuelve consultando antes de reintentar. */
    RECONCILING,
    FAILED;

    public boolean isFinal() {
        return this == AUTHORIZED || this == REJECTED || this == FAILED;
    }
}
