package com.facturacion.presentation.rest.v1.mapper;

import com.facturacion.application.port.in.ResultadoEmision;
import com.facturacion.domain.factura.AlicuotaIva;
import com.facturacion.domain.factura.ComprobanteAsociado;
import com.facturacion.domain.factura.DatosFactura;
import com.facturacion.domain.factura.Importes;
import com.facturacion.domain.factura.MensajeAutoridad;
import com.facturacion.domain.factura.Moneda;
import com.facturacion.domain.factura.PeriodoServicio;
import com.facturacion.domain.factura.Receptor;
import com.facturacion.presentation.rest.v1.dto.CreateInvoiceRequest;
import com.facturacion.presentation.rest.v1.dto.InvoiceResponse;
import com.facturacion.presentation.rest.v1.dto.InvoiceResponse.AuthorityMessage;
import com.facturacion.presentation.rest.v1.dto.VoucherType;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/** Traducción entre el JSON público (inglés, snake_case) y el modelo de dominio. */
@Component
public class InvoiceApiMapper {

    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");

    /** Ruta de cada campo del dominio en el JSON público, para informar errores con el nombre que ve el cliente. */
    private static final Map<String, String> CAMPOS_API = Map.ofEntries(
            Map.entry("puntoVenta", "point_of_sale"),
            Map.entry("tipo", "voucher_type"),
            Map.entry("concepto", "concept"),
            Map.entry("fecha", "date"),
            Map.entry("receptor", "receiver"),
            Map.entry("receptor.tipoDocumento", "receiver.document_type"),
            Map.entry("receptor.numeroDocumento", "receiver.document_number"),
            Map.entry("receptor.condicionIvaId", "receiver.vat_condition_id"),
            Map.entry("importes", "amounts"),
            Map.entry("importes.total", "amounts.total"),
            Map.entry("importes.noGravado", "amounts.untaxed"),
            Map.entry("importes.neto", "amounts.net"),
            Map.entry("importes.exento", "amounts.exempt"),
            Map.entry("importes.tributos", "amounts.other_taxes"),
            Map.entry("importes.iva", "amounts.vat"),
            Map.entry("alicuotasIva", "vat_breakdown"),
            Map.entry("alicuotasIva.tasa", "vat_breakdown.rate"),
            Map.entry("alicuotasIva.baseImponible", "vat_breakdown.taxable_base"),
            Map.entry("alicuotasIva.importe", "vat_breakdown.amount"),
            Map.entry("periodoServicio", "service_period"),
            Map.entry("periodoServicio.hasta", "service_period.to"),
            Map.entry("moneda.codigo", "currency.code"),
            Map.entry("moneda.cotizacion", "currency.exchange_rate"),
            Map.entry("comprobantesAsociados.tipo", "associated_vouchers.voucher_type"),
            Map.entry("comprobantesAsociados.puntoVenta", "associated_vouchers.point_of_sale"),
            Map.entry("comprobantesAsociados.numero", "associated_vouchers.number"),
            Map.entry("comprobantesAsociados.cuitEmisor", "associated_vouchers.issuer_cuit"),
            Map.entry("idempotencyKey", "Idempotency-Key"));

    private final Clock clock;

    public InvoiceApiMapper(Clock clock) {
        this.clock = clock;
    }

    /** @throws com.facturacion.domain.factura.FacturaInvalidaException si los datos no cumplen las reglas fiscales */
    public DatosFactura aDatosFactura(CreateInvoiceRequest pedido, int puntoVenta) {
        CreateInvoiceRequest.Receiver receptor = pedido.receiver();
        CreateInvoiceRequest.Amounts importes = pedido.amounts();
        return new DatosFactura(
                puntoVenta,
                pedido.voucherType().dominio(),
                pedido.concept().dominio(),
                pedido.date() != null ? pedido.date() : LocalDate.now(clock.withZone(ARGENTINA)),
                new Receptor(receptor.documentType().dominio(), receptor.documentNumber(), receptor.vatConditionId()),
                new Importes(importes.total(), importes.untaxed(), importes.net(), importes.exempt(),
                        importes.otherTaxes(), importes.vat()),
                lista(pedido.vatBreakdown(),
                        iva -> new AlicuotaIva(iva.rate().dominio(), iva.taxableBase(), iva.amount())),
                pedido.servicePeriod() == null ? null : new PeriodoServicio(
                        pedido.servicePeriod().from(), pedido.servicePeriod().to(),
                        pedido.servicePeriod().paymentDueDate()),
                pedido.currency() == null ? null
                        : new Moneda(pedido.currency().code(), pedido.currency().exchangeRate()),
                lista(pedido.associatedVouchers(), asociado -> new ComprobanteAsociado(
                        asociado.voucherType().dominio(), asociado.pointOfSale(), asociado.number(),
                        asociado.issuerCuit(), asociado.date())));
    }

    public InvoiceResponse aRespuesta(ResultadoEmision resultado) {
        return new InvoiceResponse(
                resultado.facturaId().toString(),
                "invoice",
                resultado.estado().name().toLowerCase(Locale.ROOT),
                resultado.puntoVenta(),
                VoucherType.desde(resultado.tipo()),
                resultado.numero(),
                resultado.cae(),
                resultado.caeVencimiento(),
                mensajes(resultado.observaciones()),
                mensajes(resultado.errores()));
    }

    /** Ruta pública de un campo del dominio, por ejemplo receptor.numeroDocumento a receiver.document_number. */
    public static String campoApi(String campoDominio) {
        if (campoDominio == null) {
            return null;
        }
        return CAMPOS_API.getOrDefault(campoDominio, aSnakeCase(campoDominio));
    }

    public static String aSnakeCase(String ruta) {
        return ruta.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    private static List<AuthorityMessage> mensajes(List<MensajeAutoridad> mensajes) {
        return mensajes.stream().map(m -> new AuthorityMessage(m.codigo(), m.mensaje())).toList();
    }

    private static <A, B> List<B> lista(List<A> origen, Function<A, B> conversion) {
        return origen == null ? List.of() : origen.stream().map(conversion).toList();
    }
}
