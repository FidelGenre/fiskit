package com.invoicing.application.port.in;

import com.invoicing.domain.invoice.Taxpayer;
import java.util.Optional;

/** Looks up a CUIT in the tax authority's registry, with the platform's own credential. */
public interface LookupTaxpayerUseCase {

    /**
     * @return empty if the CUIT does not exist
     * @throws InvalidDataException if the CUIT is not valid
     * @throws TaxpayerLookupUnavailableException if the registry cannot be queried now
     */
    Optional<Taxpayer> find(long cuit);
}
