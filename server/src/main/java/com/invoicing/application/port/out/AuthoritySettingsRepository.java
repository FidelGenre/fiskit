package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.Environment;
import java.util.Optional;
import java.util.UUID;

/** Per-company and per-environment defaults for working with the tax authority. */
public interface AuthoritySettingsRepository {

    Optional<Integer> defaultPointOfSale(UUID tenantId, Environment environment);

    /** @param pointOfSale null clears it */
    void saveDefaultPointOfSale(UUID tenantId, Environment environment, Integer pointOfSale);
}
