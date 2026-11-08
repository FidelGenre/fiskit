package com.invoicing.application.port.out;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
import com.invoicing.domain.invoice.AuthorityMessage;
import java.util.List;

/** Technical or access failure while talking to WSFE. Business rejections do not use this exception. */
public class AuthorityInvoicingException extends LocalizedException {

    public enum Reason {
        /** The tax authority did not respond or reported an internal error (codes 500 to 502). */
        AUTHORITY_UNAVAILABLE(true),
        /** The tax authority did not accept the ticket or the represented CUIT (codes 600 and 601). */
        AUTHENTICATION_REJECTED(false),
        /** The tax authority rejected the query, for example a nonexistent point of sale. */
        REQUEST_REJECTED(false),
        /** The tax authority returned something that cannot be interpreted. */
        INVALID_RESPONSE(false),
        /** The CAE request may have reached the tax authority, but the response is unknown. */
        UNCERTAIN_RESULT(true),
        /** Another request is issuing on the same point of sale and type. */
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

    public AuthorityInvoicingException(Reason reason, Message message) {
        this(reason, List.of(), message, null);
    }

    public AuthorityInvoicingException(Reason reason, List<AuthorityMessage> errors, Message message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
        this.errors = List.copyOf(errors);
    }

    public Reason reason() {
        return reason;
    }

    /** Errors reported by the tax authority, if any. */
    public List<AuthorityMessage> errors() {
        return errors;
    }

    public boolean retryable() {
        return reason.retryable();
    }
}
