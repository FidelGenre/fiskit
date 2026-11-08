package com.facturacion.domain.factura;

import java.math.BigDecimal;

/** Detalle de IVA por alícuota. La autoridad fiscal valida que el importe corresponda a la base y la tasa. */
public record AlicuotaIva(TasaIva tasa, BigDecimal baseImponible, BigDecimal importe) {

    public AlicuotaIva {
        if (tasa == null) {
            throw new FacturaInvalidaException("alicuotasIva.tasa", "La tasa de IVA es obligatoria");
        }
        if (baseImponible == null || importe == null) {
            throw new FacturaInvalidaException("alicuotasIva", "La base imponible y el importe son obligatorios");
        }
        baseImponible = Importes.dinero("alicuotasIva.baseImponible", baseImponible);
        importe = Importes.dinero("alicuotasIva.importe", importe);
    }
}
