package com.facturacion.application.port.out;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Exclusión mutua entre todas las instancias. La autoridad fiscal numera de forma correlativa por CUIT, punto de
 * venta y tipo, así que solo una emisión por clave puede estar en curso.
 */
public interface BloqueoNumeracionPort {

    /**
     * @throws FacturacionAutoridadException con motivo NUMERACION_OCUPADA si no se obtiene el bloqueo a tiempo
     */
    <T> T ejecutarConBloqueo(UUID tenantId, String clave, Supplier<T> accion);
}
