package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.Environment;
import java.util.Optional;
import java.util.UUID;

/** Valores por defecto de cada empresa y ambiente para operar con la autoridad fiscal. */
public interface AuthoritySettingsRepository {

    Optional<Integer> defaultPointOfSale(UUID tenantId, Environment environment);

    /** @param puntoVenta null lo borra */
    void saveDefaultPointOfSale(UUID tenantId, Environment environment, Integer pointOfSale);
}
