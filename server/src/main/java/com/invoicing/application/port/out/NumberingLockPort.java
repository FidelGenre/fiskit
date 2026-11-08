package com.invoicing.application.port.out;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Exclusión mutua entre todas las instancias. La autoridad fiscal numera de forma correlativa por CUIT, punto de
 * venta y tipo, así que solo una emisión por clave puede estar en curso.
 */
public interface NumberingLockPort {

    /**
     * @throws FacturacionAutoridadException con motivo NUMERACION_OCUPADA si no se obtiene el bloqueo a tiempo
     */
    <T> T runWithLock(UUID tenantId, String key, Supplier<T> action);
}
