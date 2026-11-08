package com.facturacion.infrastructure.autoridad.wsfe;

import com.facturacion.application.port.out.FacturacionAutoridadPort.ComprobanteRegistrado;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.TicketAcceso;
import com.facturacion.domain.factura.AlicuotaIva;
import com.facturacion.domain.factura.ComprobanteAsociado;
import com.facturacion.domain.factura.DatosFactura;
import com.facturacion.domain.factura.MensajeAutoridad;
import com.facturacion.domain.factura.PeriodoServicio;
import com.facturacion.infrastructure.autoridad.wsfe.generated.AlicIva;
import com.facturacion.infrastructure.autoridad.wsfe.generated.ArrayOfAlicIva;
import com.facturacion.infrastructure.autoridad.wsfe.generated.ArrayOfCbteAsoc;
import com.facturacion.infrastructure.autoridad.wsfe.generated.ArrayOfErr;
import com.facturacion.infrastructure.autoridad.wsfe.generated.ArrayOfFECAEDetRequest;
import com.facturacion.infrastructure.autoridad.wsfe.generated.ArrayOfObs;
import com.facturacion.infrastructure.autoridad.wsfe.generated.CbteAsoc;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FEAuthRequest;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECAECabRequest;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECAEDetRequest;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECAERequest;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECompConsResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Traducción entre el modelo propio y las clases JAXB de WSFEv1. */
final class WsfeMapper {

    private static final DateTimeFormatter FECHA_AUTORIDAD = DateTimeFormatter.BASIC_ISO_DATE;

    private WsfeMapper() {
    }

    static FEAuthRequest auth(TicketAcceso ticket, CredencialDescifrada credencial) {
        FEAuthRequest auth = new FEAuthRequest();
        auth.setToken(ticket.token());
        auth.setSign(ticket.sign());
        auth.setCuit(credencial.cuit());
        return auth;
    }

    static FECAERequest pedidoCae(DatosFactura datos, long numero) {
        FECAECabRequest cabecera = new FECAECabRequest();
        cabecera.setCantReg(1);
        cabecera.setPtoVta(datos.puntoVenta());
        cabecera.setCbteTipo(datos.tipo().codigo());

        ArrayOfFECAEDetRequest detalles = new ArrayOfFECAEDetRequest();
        detalles.getFECAEDetRequest().add(detalle(datos, numero));

        FECAERequest pedido = new FECAERequest();
        pedido.setFeCabReq(cabecera);
        pedido.setFeDetReq(detalles);
        return pedido;
    }

    private static FECAEDetRequest detalle(DatosFactura datos, long numero) {
        FECAEDetRequest detalle = new FECAEDetRequest();
        detalle.setConcepto(datos.concepto().codigo());
        detalle.setDocTipo(datos.receptor().tipoDocumento().codigo());
        detalle.setDocNro(datos.receptor().numeroDocumento());
        detalle.setCondicionIVAReceptorId(datos.receptor().condicionIvaId());
        detalle.setCbteDesde(numero);
        detalle.setCbteHasta(numero);
        detalle.setCbteFch(fecha(datos.fecha()));

        detalle.setImpTotal(importe(datos.importes().total()));
        detalle.setImpTotConc(importe(datos.importes().noGravado()));
        detalle.setImpNeto(importe(datos.importes().neto()));
        detalle.setImpOpEx(importe(datos.importes().exento()));
        detalle.setImpTrib(importe(datos.importes().tributos()));
        detalle.setImpIVA(importe(datos.importes().iva()));

        detalle.setMonId(datos.moneda().codigo());
        detalle.setMonCotiz(datos.moneda().cotizacion().doubleValue());

        PeriodoServicio periodo = datos.periodoServicio();
        if (periodo != null) {
            detalle.setFchServDesde(fecha(periodo.desde()));
            detalle.setFchServHasta(fecha(periodo.hasta()));
            detalle.setFchVtoPago(fecha(periodo.vencimientoPago()));
        }
        // La autoridad fiscal rechaza la lista vacía: si no hay elementos, el nodo no se envía
        if (!datos.alicuotasIva().isEmpty()) {
            ArrayOfAlicIva iva = new ArrayOfAlicIva();
            datos.alicuotasIva().forEach(alicuota -> iva.getAlicIva().add(alicuota(alicuota)));
            detalle.setIva(iva);
        }
        if (!datos.comprobantesAsociados().isEmpty()) {
            ArrayOfCbteAsoc asociados = new ArrayOfCbteAsoc();
            datos.comprobantesAsociados().forEach(asociado -> asociados.getCbteAsoc().add(asociado(asociado)));
            detalle.setCbtesAsoc(asociados);
        }
        return detalle;
    }

    private static AlicIva alicuota(AlicuotaIva alicuota) {
        AlicIva iva = new AlicIva();
        iva.setId(alicuota.tasa().codigo());
        iva.setBaseImp(importe(alicuota.baseImponible()));
        iva.setImporte(importe(alicuota.importe()));
        return iva;
    }

    private static CbteAsoc asociado(ComprobanteAsociado asociado) {
        CbteAsoc cbte = new CbteAsoc();
        cbte.setTipo(asociado.tipo().codigo());
        cbte.setPtoVta(asociado.puntoVenta());
        cbte.setNro(asociado.numero());
        if (asociado.cuitEmisor() != null) {
            cbte.setCuit(asociado.cuitEmisor().toString());
        }
        if (asociado.fecha() != null) {
            cbte.setCbteFch(fecha(asociado.fecha()));
        }
        return cbte;
    }

    static ComprobanteRegistrado comprobante(FECompConsResponse registro) {
        return new ComprobanteRegistrado(
                registro.getCbteDesde(),
                registro.getDocTipo(),
                registro.getDocNro(),
                fecha(registro.getCbteFch()),
                BigDecimal.valueOf(registro.getImpTotal()),
                registro.getCodAutorizacion(),
                fecha(registro.getFchVto()));
    }

    static List<MensajeAutoridad> errores(ArrayOfErr errores) {
        if (errores == null) {
            return List.of();
        }
        return errores.getErr().stream().map(e -> new MensajeAutoridad(e.getCode(), e.getMsg())).toList();
    }

    static List<MensajeAutoridad> observaciones(ArrayOfObs observaciones) {
        if (observaciones == null) {
            return List.of();
        }
        return observaciones.getObs().stream().map(o -> new MensajeAutoridad(o.getCode(), o.getMsg())).toList();
    }

    static LocalDate fecha(String valor) {
        return valor == null || valor.isBlank() ? null : LocalDate.parse(valor.trim(), FECHA_AUTORIDAD);
    }

    private static String fecha(LocalDate fecha) {
        return FECHA_AUTORIDAD.format(fecha);
    }

    /** WSFE define los importes como xsd:double; con 2 decimales la conversión es exacta al serializar. */
    private static double importe(BigDecimal valor) {
        return valor.doubleValue();
    }
}
