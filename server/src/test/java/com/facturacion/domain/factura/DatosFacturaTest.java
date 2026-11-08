package com.facturacion.domain.factura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.support.FacturasDePrueba;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class DatosFacturaTest {

    private static final LocalDate FECHA = FacturasDePrueba.FECHA;
    private static final Receptor CONSUMIDOR_FINAL = new Receptor(TipoDocumento.CONSUMIDOR_FINAL, 0, 5);

    @Test
    void unaFacturaValidaNormalizaImportesYCompletaValoresPorDefecto() {
        DatosFactura datos = new DatosFactura(1, TipoComprobante.FACTURA_C, Concepto.PRODUCTOS, FECHA,
                CONSUMIDOR_FINAL, new Importes(new BigDecimal("50"), null, new BigDecimal("50.0"), null, null, null),
                null, null, null, null);

        assertThat(datos.importes().total()).isEqualByComparingTo("50").hasToString("50.00");
        assertThat(datos.importes().iva()).hasToString("0.00");
        assertThat(datos.moneda()).isEqualTo(Moneda.PESOS);
        assertThat(datos.alicuotasIva()).isEmpty();
    }

    @Test
    void elCuitDelReceptorDebeTenerDigitoVerificadorValido() {
        assertInvalida("receptor.numeroDocumento", () -> new Receptor(TipoDocumento.CUIT, 20111111113L, 1));
    }

    @Test
    void laCondicionIvaDelReceptorEsObligatoria() {
        assertInvalida("receptor.condicionIvaId", () -> new Receptor(TipoDocumento.CUIT, 20111111112L, 0));
    }

    @Test
    void elTotalDebeSerLaSumaDeLosParciales() {
        assertInvalida("importes.total", () -> new Importes(
                new BigDecimal("121.01"), null, new BigDecimal("100"), null, null, new BigDecimal("21")));
    }

    @Test
    void losImportesAdmitenSoloDosDecimales() {
        assertInvalida("importes.neto", () -> new Importes(
                new BigDecimal("100.00"), null, new BigDecimal("100.001"), null, null, null));
    }

    @Test
    void elIvaDebeCoincidirConLasAlicuotas() {
        assertInvalida("alicuotasIva", () -> new DatosFactura(1, TipoComprobante.FACTURA_B, Concepto.PRODUCTOS,
                FECHA, CONSUMIDOR_FINAL,
                new Importes(new BigDecimal("121"), null, new BigDecimal("100"), null, null, new BigDecimal("21")),
                List.of(new AlicuotaIva(TasaIva.IVA_21, new BigDecimal("100"), new BigDecimal("20"))),
                null, null, null));
    }

    @Test
    void elNetoGravadoRequiereAlicuotas() {
        assertInvalida("alicuotasIva", () -> new DatosFactura(1, TipoComprobante.FACTURA_B, Concepto.PRODUCTOS,
                FECHA, CONSUMIDOR_FINAL,
                new Importes(new BigDecimal("100"), null, new BigDecimal("100"), null, null, null),
                null, null, null, null));
    }

    @Test
    void losComprobantesCNoDiscriminanIva() {
        assertInvalida("importes", () -> new DatosFactura(1, TipoComprobante.FACTURA_C, Concepto.PRODUCTOS,
                FECHA, CONSUMIDOR_FINAL,
                new Importes(new BigDecimal("121"), null, new BigDecimal("100"), null, null, new BigDecimal("21")),
                List.of(new AlicuotaIva(TasaIva.IVA_21, new BigDecimal("100"), new BigDecimal("21"))),
                null, null, null));
    }

    @Test
    void losServiciosRequierenPeriodo() {
        assertInvalida("periodoServicio", () -> new DatosFactura(1, TipoComprobante.FACTURA_C, Concepto.SERVICIOS,
                FECHA, CONSUMIDOR_FINAL,
                new Importes(new BigDecimal("10"), null, new BigDecimal("10"), null, null, null),
                null, null, null, null));
    }

    @Test
    void laMonedaPesosTieneCotizacionUno() {
        assertInvalida("moneda.cotizacion", () -> new Moneda("PES", new BigDecimal("2")));
    }

    private static void assertInvalida(String campo, Executable construccion) {
        assertThatThrownBy(construccion::execute)
                .isInstanceOfSatisfying(FacturaInvalidaException.class, e -> assertThat(e.campo()).isEqualTo(campo));
    }
}
