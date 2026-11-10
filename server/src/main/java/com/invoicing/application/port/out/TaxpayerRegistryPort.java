package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.invoice.Taxpayer;
import java.util.Optional;

/** The tax authority's taxpayer registry (constancia de inscripción). */
public interface TaxpayerRegistryPort {

    /**
     * @param credential the credential whose CUIT makes the query, with its ticket for the registry service
     * @return empty if the CUIT does not exist
     * @throws AuthorityInvoicingException if the registry does not answer or rejects the query
     */
    Optional<Taxpayer> find(AccessTicket ticket, DecryptedCredential credential, long cuit);
}
