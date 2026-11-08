package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AuthorityService;
import com.invoicing.domain.certificate.AccessTicket;

public interface AuthorityAuthenticationPort {

    /**
     * Devuelve un ticket utilizable, reutilizando el guardado mientras siga vigente.
     * No debe llamarse dentro de una transacción que dependa del resultado de la autoridad fiscal.
     *
     * @throws AutenticacionAutoridadException si no se puede obtener un ticket
     */
    AccessTicket getTicket(DecryptedCredential credential, AuthorityService service);
}
