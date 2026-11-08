package com.facturacion.application.port.out;

import com.facturacion.domain.certificado.Ambiente;
import java.util.Optional;
import java.util.UUID;

/** Valores por defecto de cada empresa y ambiente para operar con la autoridad fiscal. */
public interface ConfiguracionAutoridadRepository {

    Optional<Integer> puntoVentaPorDefecto(UUID tenantId, Ambiente ambiente);

    /** @param puntoVenta null lo borra */
    void guardarPuntoVentaPorDefecto(UUID tenantId, Ambiente ambiente, Integer puntoVenta);
}
