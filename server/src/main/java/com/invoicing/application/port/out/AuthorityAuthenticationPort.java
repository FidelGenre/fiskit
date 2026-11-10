package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AuthorityService;
import com.invoicing.domain.certificate.AccessTicket;

public interface AuthorityAuthenticationPort {

    /**
     * Returns a usable ticket, reusing the stored one while it is still valid.
     * Must not be called inside a transaction that depends on the tax authority's result.
     *
     * @throws AuthorityAuthenticationException if no ticket can be obtained
     */
    AccessTicket getTicket(DecryptedCredential credential, AuthorityService service);

    /**
     * Like {@link #getTicket}, for a person who says they fixed the cause (for example, authorized the
     * certificate in ARCA): the wait after a permanent error is skipped once at least the minimum wait
     * between requests has passed. The wait after transient errors is always kept.
     */
    default AccessTicket getTicketAfterFix(DecryptedCredential credential, AuthorityService service) {
        return getTicket(credential, service);
    }
}
