package com.facturacion.application.port.out;

import java.util.Objects;

/**
 * Cola de emails por enviar (outbox). Encolar es una escritura en la base: no espera al proveedor, y
 * si el proveedor falla o el servidor se reinicia, el email se reintenta igual.
 *
 * <p>Outbox of emails to send. Enqueuing is a database write: it does not wait for the provider, and
 * the email is retried if the provider fails or the server restarts.
 */
public interface BandejaEmailPort {

    void encolar(Email email);

    /**
     * @param texto versión en texto plano, para clientes de correo sin HTML
     * @param html versión con formato
     */
    record Email(String para, String asunto, String texto, String html) {

        public Email {
            Objects.requireNonNull(para, "para");
            Objects.requireNonNull(asunto, "asunto");
            Objects.requireNonNull(texto, "texto");
            Objects.requireNonNull(html, "html");
        }

        /** El cuerpo puede tener enlaces de un solo uso: nunca va a los logs. / Never log the body. */
        @Override
        public String toString() {
            return "Email[para=" + para + ", asunto=" + asunto + "]";
        }
    }
}
