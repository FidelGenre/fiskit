package com.facturacion.infrastructure.email;

import com.facturacion.application.port.out.BandejaEmailPort.Email;

/**
 * Servicio externo que entrega los emails (Resend, o el log en desarrollo).
 *
 * <p>External service that delivers emails (Resend, or the log in development).
 */
public interface ProveedorEmail {

    /**
     * @param claveIdempotencia la misma en cada reintento: si un envío anterior llegó pero no se
     *     registró (por ejemplo, un reinicio en medio de un despliegue), el proveedor no lo duplica
     * @return el id que asigna el proveedor
     * @throws EnvioFallidoException si no se pudo enviar
     */
    String enviar(Email email, String claveIdempotencia);

    /** @param reintentable false si reintentar no va a cambiar el resultado (ej. remitente inválido) */
    class EnvioFallidoException extends RuntimeException {

        private final boolean reintentable;

        public EnvioFallidoException(String mensaje, boolean reintentable) {
            super(mensaje);
            this.reintentable = reintentable;
        }

        public boolean reintentable() {
            return reintentable;
        }
    }
}
