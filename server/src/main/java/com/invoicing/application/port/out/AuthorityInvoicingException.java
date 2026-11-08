package com.invoicing.application.port.out;

import com.invoicing.domain.invoice.AuthorityMessage;
import java.util.List;

/** Fallo técnico o de acceso al hablar con WSFE. Los rechazos de negocio no usan esta excepción. */
public class AuthorityInvoicingException extends RuntimeException {

    public enum Reason {
        /** La autoridad fiscal no respondió o informó un error interno (códigos 500 a 502). */
        AUTHORITY_UNAVAILABLE(true),
        /** La autoridad fiscal no aceptó el ticket o el CUIT representado (códigos 600 y 601). */
        AUTHENTICATION_REJECTED(false),
        /** La autoridad fiscal rechazó la consulta, por ejemplo un punto de venta inexistente. */
        REQUEST_REJECTED(false),
        /** La autoridad fiscal respondió algo que no se puede interpretar. */
        INVALID_RESPONSE(false),
        /** El pedido de CAE pudo haber llegado a la autoridad fiscal, pero no se conoce la respuesta. */
        UNCERTAIN_RESULT(true),
        /** Otra petición está emitiendo en el mismo punto de venta y tipo. */
        NUMBERING_BUSY(true);

        private final boolean retryable;

        Reason(boolean retryable) {
            this.retryable = retryable;
        }

        public boolean retryable() {
            return retryable;
        }
    }

    private final Reason reason;
    private final List<AuthorityMessage> errors;

    public AuthorityInvoicingException(Reason reason, String message) {
        this(reason, List.of(), message, null);
    }

    public AuthorityInvoicingException(Reason reason, List<AuthorityMessage> errors, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
        this.errors = List.copyOf(errors);
    }

    public Reason reason() {
        return reason;
    }

    /** Errores informados por la autoridad fiscal, si los hubo. */
    public List<AuthorityMessage> errors() {
        return errors;
    }

    public boolean retryable() {
        return reason.retryable();
    }
}
