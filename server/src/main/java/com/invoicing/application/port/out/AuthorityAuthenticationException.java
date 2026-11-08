package com.invoicing.application.port.out;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
/** Failure to obtain an access ticket. The reason does not depend on the SOAP transport. */
public class AuthorityAuthenticationException extends LocalizedException {

    public enum Reason {
        /** Certificate or key invalid, expired or rejected by the tax authority. */
        INVALID_CREDENTIAL(false),
        /** The certificate does not have the service authorized at the tax authority. */
        SERVICE_NOT_AUTHORIZED(false),
        /** The tax authority already issued a valid ticket and we do not have a usable copy. */
        TICKET_ALREADY_ISSUED(false),
        /** The tax authority rejected the request, for example because of clock skew. */
        REQUEST_REJECTED(false),
        /** The tax authority did not respond or reported a temporary outage. */
        AUTHORITY_UNAVAILABLE(true),
        /** The tax authority returned something that cannot be interpreted. */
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

    public AuthorityAuthenticationException(Reason reason, Message message) {
        this(reason, null, message, null);
    }

    public AuthorityAuthenticationException(Reason reason, Message message, Throwable cause) {
        this(reason, null, message, cause);
    }

    public AuthorityAuthenticationException(Reason reason, String authorityCode, Message message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
        this.authorityCode = authorityCode;
    }

    public Reason reason() {
        return reason;
    }

    /** WSAA error code, for example cms.cert.expired. Null if the tax authority did not report one. */
    public String authorityCode() {
        return authorityCode;
    }

    public boolean retryable() {
        return reason.retryable();
    }
}
