package com.facturacion.domain.factura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;

/**
 * Datos fiscales de un comprobante, sin relación con SOAP. Un objeto construido ya cumple las
 * reglas que se pueden comprobar localmente; el resto las valida la autoridad fiscal.
 *
 * @param periodoServicio obligatorio si el concepto incluye servicios, null si no
 * @param moneda si es null, pesos
 */
public record DatosFactura(
        int puntoVenta,
        TipoComprobante tipo,
        Concepto concepto,
        LocalDate fecha,
        Receptor receptor,
        Importes importes,
        List<AlicuotaIva> alicuotasIva,
        PeriodoServicio periodoServicio,
        Moneda moneda,
        List<ComprobanteAsociado> comprobantesAsociados) {

    public DatosFactura {
        if (puntoVenta < 1 || puntoVenta > 99_999) {
            throw new FacturaInvalidaException("puntoVenta", "El punto de venta debe estar entre 1 y 99999");
        }
        obligatorio("tipo", tipo);
        obligatorio("concepto", concepto);
        obligatorio("fecha", fecha);
        obligatorio("receptor", receptor);
        obligatorio("importes", importes);
        alicuotasIva = alicuotasIva == null ? List.of() : List.copyOf(alicuotasIva);
        comprobantesAsociados = comprobantesAsociados == null ? List.of() : List.copyOf(comprobantesAsociados);
        moneda = moneda == null ? Moneda.PESOS : moneda;

        validarPeriodo(concepto, periodoServicio);
        validarIva(tipo, importes, alicuotasIva);
        if (importes.tributos().signum() > 0) {
            throw new FacturaInvalidaException("importes.tributos", "Los tributos todavía no están soportados");
        }
    }

    private static void validarPeriodo(Concepto concepto, PeriodoServicio periodo) {
        if (concepto.incluyeServicios() && periodo == null) {
            throw new FacturaInvalidaException("periodoServicio", "El período es obligatorio cuando hay servicios");
        }
        if (!concepto.incluyeServicios() && periodo != null) {
            throw new FacturaInvalidaException("periodoServicio", "El período solo se informa para servicios");
        }
    }

    private static void validarIva(TipoComprobante tipo, Importes importes, List<AlicuotaIva> alicuotas) {
        if (!tipo.discriminaIva()) {
            if (!alicuotas.isEmpty() || importes.iva().signum() != 0
                    || importes.noGravado().signum() != 0 || importes.exento().signum() != 0) {
                throw new FacturaInvalidaException("importes",
                        "Los comprobantes C no discriminan IVA: solo admiten importe neto");
            }
            return;
        }
        if (importes.neto().signum() > 0 && alicuotas.isEmpty()) {
            throw new FacturaInvalidaException("alicuotasIva", "Hay importe neto gravado sin alícuotas de IVA");
        }
        if (new HashSet<>(alicuotas.stream().map(AlicuotaIva::tasa).toList()).size() != alicuotas.size()) {
            throw new FacturaInvalidaException("alicuotasIva", "Cada tasa de IVA se informa una sola vez");
        }
        if (suma(alicuotas, AlicuotaIva::baseImponible).compareTo(importes.neto()) != 0) {
            throw new FacturaInvalidaException("alicuotasIva",
                    "La suma de las bases imponibles debe ser igual al importe neto");
        }
        if (suma(alicuotas, AlicuotaIva::importe).compareTo(importes.iva()) != 0) {
            throw new FacturaInvalidaException("alicuotasIva", "La suma de los importes de IVA debe ser igual al IVA");
        }
    }

    private static BigDecimal suma(List<AlicuotaIva> alicuotas, Function<AlicuotaIva, BigDecimal> campo) {
        return alicuotas.stream().map(campo).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static void obligatorio(String campo, Object valor) {
        if (valor == null) {
            throw new FacturaInvalidaException(campo, "El campo " + campo + " es obligatorio");
        }
    }
}
