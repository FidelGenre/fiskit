package com.facturacion.support;

import com.facturacion.domain.factura.AlicuotaIva;
import com.facturacion.domain.factura.Concepto;
import com.facturacion.domain.factura.DatosFactura;
import com.facturacion.domain.factura.Importes;
import com.facturacion.domain.factura.Receptor;
import com.facturacion.domain.factura.TasaIva;
import com.facturacion.domain.factura.TipoComprobante;
import com.facturacion.domain.factura.TipoDocumento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class FacturasDePrueba {

    public static final long CUIT_RECEPTOR = 20111111112L;
    public static final LocalDate FECHA = LocalDate.of(2026, 11, 7);

    private FacturasDePrueba() {
    }

    /** Factura A de productos: neto 100 + IVA 21% = 121. */
    public static DatosFactura facturaA() {
        return facturaA(new BigDecimal("100.00"));
    }

    public static DatosFactura facturaA(BigDecimal neto) {
        BigDecimal iva = neto.multiply(new BigDecimal("0.21")).setScale(2);
        return new DatosFactura(
                1,
                TipoComprobante.FACTURA_A,
                Concepto.PRODUCTOS,
                FECHA,
                new Receptor(TipoDocumento.CUIT, CUIT_RECEPTOR, 1),
                new Importes(neto.add(iva), null, neto, null, null, iva),
                List.of(new AlicuotaIva(TasaIva.IVA_21, neto, iva)),
                null,
                null,
                List.of());
    }
}
