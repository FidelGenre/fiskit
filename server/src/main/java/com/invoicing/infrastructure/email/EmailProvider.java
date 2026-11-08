package com.invoicing.infrastructure.email;

import com.invoicing.application.port.out.EmailOutboxPort.Email;

/**
 * Servicio externo que entrega los emails (Resend, o el log en desarrollo).
 *
 * <p>External service that delivers emails (Resend, or the log in development).
 */
public interface EmailProvider {

    /**
     * @param claveIdempotencia la misma en cada reintento: si un envío anterior llegó pero no se
     *     registró (por ejemplo, un reinicio en medio de un despliegue), el proveedor no lo duplica
     * @return el id que asigna el proveedor
     * @throws EnvioFallidoException si no se pudo enviar
     */
    String send(Email email, String idempotencyKey);

    /** @param reintentable false si reintentar no va a cambiar el resultado (ej. remitente inválido) */
    class SendFailedException extends RuntimeException {

        private final boolean retryable;

        public SendFailedException(String message, boolean retryable) {
            super(message);
            this.retryable = retryable;
        }

        public boolean retryable() {
            return retryable;
        }
    }
}
