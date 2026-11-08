package com.invoicing.application.port.out;

/** Fallo al obtener un ticket de acceso. El motivo no depende del transporte SOAP. */
public class AuthorityAuthenticationException extends RuntimeException {

    public enum Reason {
        /** Certificado o clave inválidos, vencidos o rechazados por la autoridad fiscal. */
        INVALID_CREDENTIAL(false),
        /** El certificado no tiene el servicio autorizado en la autoridad fiscal. */
        SERVICE_NOT_AUTHORIZED(false),
        /** La autoridad fiscal ya emitió un ticket vigente y no tenemos una copia utilizable. */
        TICKET_ALREADY_ISSUED(false),
        /** La autoridad fiscal rechazó el pedido, por ejemplo por desfase del reloj. */
        REQUEST_REJECTED(false),
        /** La autoridad fiscal no respondió o informó una indisponibilidad temporal. */
        AUTHORITY_UNAVAILABLE(true),
        /** La autoridad fiscal respondió algo que no se puede interpretar. */
        INVALID_RESPONSE(false);

        private final boolean retryable;

        Reason(boolean retryable) {
            this.retryable = retryable;
        }

        public boolean retryable() {
            return retryable;
        }
    }

    private final Reason reason;
    private final String authorityCode;

    public AuthorityAuthenticationException(Reason reason, String message) {
        this(reason, null, message, null);
    }

    public AuthorityAuthenticationException(Reason reason, String message, Throwable cause) {
        this(reason, null, message, cause);
    }

    public AuthorityAuthenticationException(Reason reason, String authorityCode, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
        this.authorityCode = authorityCode;
    }

    public Reason reason() {
        return reason;
    }

    /** Código de error de WSAA, por ejemplo cms.cert.expired. Es null si la autoridad fiscal no lo informó. */
    public String authorityCode() {
        return authorityCode;
    }

    public boolean retryable() {
        return reason.retryable();
    }
}
