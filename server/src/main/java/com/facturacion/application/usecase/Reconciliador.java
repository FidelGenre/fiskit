package com.facturacion.application.usecase;

import com.facturacion.application.port.out.FacturaRepository;
import com.facturacion.application.port.out.FacturacionAutoridadPort;
import com.facturacion.application.port.out.FacturacionAutoridadPort.ComprobanteRegistrado;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.TicketAcceso;
import com.facturacion.domain.factura.DatosFactura;
import com.facturacion.domain.factura.Factura;
import com.facturacion.domain.factura.TipoComprobante;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Resuelve facturas que pudieron llegar a la autoridad fiscal sin que se conozca el resultado. Lo usan
 * la emisión (al reintentar) y el reconciliador en segundo plano, así ambos aplican la misma regla.
 *
 * <p>Debe ejecutarse con el bloqueo de numeración tomado: si no, otra emisión podría usar el número
 * mientras se consulta.
 */
final class Reconciliador {

    private final FacturacionAutoridadPort wsfe;
    private final FacturaRepository facturas;

    Reconciliador(FacturacionAutoridadPort wsfe, FacturaRepository facturas) {
        this.wsfe = wsfe;
        this.facturas = facturas;
    }

    /**
     * Consulta el número en la autoridad fiscal. Devuelve AUTHORIZED si el comprobante registrado es
     * este, o PENDING sin número si no existe o es otro, y entonces se puede volver a emitir.
     *
     * @throws com.facturacion.application.port.out.FacturacionAutoridadException si la consulta falla;
     *     la factura queda como estaba
     */
    Factura reconciliar(UUID tenantId, UUID facturaId, CredencialDescifrada credencial, TicketAcceso ticket,
            int puntoVenta, TipoComprobante tipo, long numero, Huella huella) {
        Optional<ComprobanteRegistrado> registrado = wsfe.consultar(ticket, credencial, puntoVenta, tipo, numero);

        if (registrado.isPresent() && huella.coincide(registrado.get())) {
            ComprobanteRegistrado comprobante = registrado.get();
            return facturas.registrarAutorizacion(tenantId, facturaId, numero,
                    comprobante.cae(), comprobante.caeVencimiento(), List.of());
        }
        String motivo = registrado.isPresent()
                ? "La autoridad fiscal registra otro comprobante con el número " + numero
                : "La autoridad fiscal no registra el comprobante número " + numero;
        return facturas.liberarNumero(tenantId, facturaId, motivo);
    }

    /**
     * Clave del bloqueo: la autoridad fiscal numera de forma correlativa por ambiente, CUIT, punto de
     * venta y tipo de comprobante.
     */
    static String claveNumeracion(CredencialDescifrada credencial, int puntoVenta, TipoComprobante tipo) {
        return String.join(":", "wsfe", credencial.ambiente().name(), Long.toString(credencial.cuit()),
                Integer.toString(puntoVenta), Integer.toString(tipo.codigo()));
    }

    /** Datos con los que se reconoce que el comprobante registrado en la autoridad fiscal es el nuestro. */
    record Huella(int tipoDocumento, long numeroDocumento, LocalDate fecha, BigDecimal total) {

        static Huella de(DatosFactura datos) {
            return new Huella(datos.receptor().tipoDocumento().codigo(), datos.receptor().numeroDocumento(),
                    datos.fecha(), datos.importes().total());
        }

        static Huella de(FacturaRepository.FacturaPorReconciliar factura) {
            return new Huella(factura.tipoDocumento(), factura.numeroDocumento(), factura.fecha(), factura.total());
        }

        boolean coincide(ComprobanteRegistrado registrado) {
            return registrado.tipoDocumento() == tipoDocumento
                    && registrado.numeroDocumento() == numeroDocumento
                    && fecha.equals(registrado.fecha())
                    && registrado.total().compareTo(total) == 0;
        }
    }
}
