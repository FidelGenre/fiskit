package com.facturacion.infrastructure.autoridad.wsfe;

import static com.facturacion.application.port.out.FacturacionAutoridadException.Motivo.AUTORIDAD_NO_DISPONIBLE;
import static com.facturacion.application.port.out.FacturacionAutoridadException.Motivo.AUTENTICACION_RECHAZADA;
import static com.facturacion.application.port.out.FacturacionAutoridadException.Motivo.RESPUESTA_INVALIDA;
import static com.facturacion.application.port.out.FacturacionAutoridadException.Motivo.RESULTADO_INCIERTO;
import static com.facturacion.application.port.out.FacturacionAutoridadException.Motivo.SOLICITUD_RECHAZADA;

import com.facturacion.application.port.out.FacturacionAutoridadException;
import com.facturacion.application.port.out.FacturacionAutoridadPort;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.TicketAcceso;
import com.facturacion.domain.factura.DatosFactura;
import com.facturacion.domain.factura.MensajeAutoridad;
import com.facturacion.domain.factura.TipoComprobante;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECAEDetResponse;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECAEResponse;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECAESolicitar;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECAESolicitarResponse;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECompConsultaReq;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECompConsultaResponse;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECompConsultar;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECompConsultarResponse;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECompUltimoAutorizado;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FECompUltimoAutorizadoResponse;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FEParamGetPtosVenta;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FEParamGetPtosVentaResponse;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FEPtoVentaResponse;
import com.facturacion.infrastructure.autoridad.wsfe.generated.FERecuperaLastCbteResponse;
import com.facturacion.infrastructure.autoridad.wsfe.generated.PtoVenta;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.oxm.XmlMappingException;
import org.springframework.stereotype.Component;
import org.springframework.ws.WebServiceException;
import org.springframework.ws.client.WebServiceIOException;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.SoapFaultClientException;
import org.springframework.ws.soap.client.core.SoapActionCallback;

/**
 * Cliente SOAP de WSFEv1. Traduce todo error de transporte, SOAP o la autoridad fiscal a {@link FacturacionAutoridadException}
 * o a un rechazo estructurado; nada de SOAP sale de esta clase.
 */
@Component
public class WsfeSoapClient implements FacturacionAutoridadPort {

    private static final String SOAP_ACTION = "http://ar.gov.afip.dif.FEV1/";
    /** "No existen datos en nuestros registros", según la tabla de errores del manual de WSFEv1. */
    private static final int SIN_DATOS = 602;

    private final WebServiceTemplate template;
    private final WsfeProperties properties;

    public WsfeSoapClient(
            @Qualifier("wsfeWebServiceTemplate") WebServiceTemplate template, WsfeProperties properties) {
        this.template = template;
        this.properties = properties;
    }

    @Override
    public long ultimoAutorizado(
            TicketAcceso ticket, CredencialDescifrada credencial, int puntoVenta, TipoComprobante tipo) {
        FECompUltimoAutorizado pedido = new FECompUltimoAutorizado();
        pedido.setAuth(WsfeMapper.auth(ticket, credencial));
        pedido.setPtoVta(puntoVenta);
        pedido.setCbteTipo(tipo.codigo());

        FERecuperaLastCbteResponse respuesta = invocar(credencial.ambiente(), "FECompUltimoAutorizado", pedido,
                FECompUltimoAutorizadoResponse.class, false)
                .getFECompUltimoAutorizadoResult();
        if (respuesta == null) {
            throw new FacturacionAutoridadException(RESPUESTA_INVALIDA, "WSFE devolvió una respuesta vacía");
        }
        List<MensajeAutoridad> errores = WsfeMapper.errores(respuesta.getErrors());
        if (!errores.isEmpty()) {
            throw errorDeAutoridad("FECompUltimoAutorizado", errores);
        }
        return respuesta.getCbteNro();
    }

    @Override
    public RespuestaCae solicitarCae(
            TicketAcceso ticket, CredencialDescifrada credencial, DatosFactura datos, long numero) {
        FECAESolicitar pedido = new FECAESolicitar();
        pedido.setAuth(WsfeMapper.auth(ticket, credencial));
        pedido.setFeCAEReq(WsfeMapper.pedidoCae(datos, numero));

        FECAEResponse respuesta = invocar(credencial.ambiente(), "FECAESolicitar", pedido,
                FECAESolicitarResponse.class, true)
                .getFECAESolicitarResult();
        if (respuesta == null) {
            throw new FacturacionAutoridadException(RESULTADO_INCIERTO, "WSFE devolvió una respuesta vacía al pedir el CAE");
        }

        List<MensajeAutoridad> errores = WsfeMapper.errores(respuesta.getErrors());
        Optional<FacturacionAutoridadException> infraestructura = errorDeInfraestructura("FECAESolicitar", errores);
        if (infraestructura.isPresent()) {
            throw infraestructura.get();
        }

        FECAEDetResponse detalle = respuesta.getFeDetResp() == null || respuesta.getFeDetResp().getFECAEDetResponse().isEmpty()
                ? null
                : respuesta.getFeDetResp().getFECAEDetResponse().getFirst();
        if (detalle == null) {
            if (errores.isEmpty()) {
                throw new FacturacionAutoridadException(RESULTADO_INCIERTO, "WSFE no informó el resultado del comprobante");
            }
            return new RespuestaCae(false, null, null, List.of(), errores);
        }

        List<MensajeAutoridad> observaciones = WsfeMapper.observaciones(detalle.getObservaciones());
        if (!"A".equals(detalle.getResultado())) {
            return new RespuestaCae(false, null, null, observaciones, errores);
        }
        try {
            if (detalle.getCAE() == null || detalle.getCAE().isBlank() || detalle.getCbteDesde() != numero) {
                throw new FacturacionAutoridadException(RESULTADO_INCIERTO,
                        "WSFE aprobó el comprobante sin CAE o con otro número");
            }
            return new RespuestaCae(true, detalle.getCAE().trim(), WsfeMapper.fecha(detalle.getCAEFchVto()),
                    observaciones, errores);
        } catch (DateTimeParseException e) {
            throw new FacturacionAutoridadException(RESULTADO_INCIERTO, List.of(),
                    "WSFE informó un vencimiento de CAE inválido", e);
        }
    }

    @Override
    public Optional<ComprobanteRegistrado> consultar(TicketAcceso ticket, CredencialDescifrada credencial,
            int puntoVenta, TipoComprobante tipo, long numero) {
        FECompConsultaReq consulta = new FECompConsultaReq();
        consulta.setPtoVta(puntoVenta);
        consulta.setCbteTipo(tipo.codigo());
        consulta.setCbteNro(numero);
        FECompConsultar pedido = new FECompConsultar();
        pedido.setAuth(WsfeMapper.auth(ticket, credencial));
        pedido.setFeCompConsReq(consulta);

        FECompConsultaResponse respuesta = invocar(credencial.ambiente(), "FECompConsultar", pedido,
                FECompConsultarResponse.class, false)
                .getFECompConsultarResult();
        if (respuesta == null) {
            throw new FacturacionAutoridadException(RESPUESTA_INVALIDA, "WSFE devolvió una respuesta vacía");
        }
        List<MensajeAutoridad> errores = WsfeMapper.errores(respuesta.getErrors());
        if (errores.stream().anyMatch(e -> e.codigo() == SIN_DATOS)) {
            return Optional.empty();
        }
        if (!errores.isEmpty()) {
            throw errorDeAutoridad("FECompConsultar", errores);
        }
        if (respuesta.getResultGet() == null || !"A".equals(respuesta.getResultGet().getResultado())) {
            return Optional.empty();
        }
        try {
            return Optional.of(WsfeMapper.comprobante(respuesta.getResultGet()));
        } catch (DateTimeParseException e) {
            throw new FacturacionAutoridadException(RESPUESTA_INVALIDA, List.of(), "WSFE devolvió fechas inválidas", e);
        }
    }

    @Override
    public List<PuntoVentaAutoridad> puntosVenta(TicketAcceso ticket, CredencialDescifrada credencial) {
        FEParamGetPtosVenta pedido = new FEParamGetPtosVenta();
        pedido.setAuth(WsfeMapper.auth(ticket, credencial));

        FEPtoVentaResponse respuesta = invocar(credencial.ambiente(), "FEParamGetPtosVenta", pedido,
                FEParamGetPtosVentaResponse.class, false)
                .getFEParamGetPtosVentaResult();
        if (respuesta == null) {
            throw new FacturacionAutoridadException(RESPUESTA_INVALIDA, "WSFE devolvió una respuesta vacía");
        }
        List<MensajeAutoridad> errores = WsfeMapper.errores(respuesta.getErrors());
        if (errores.stream().anyMatch(e -> e.codigo() == SIN_DATOS)) {
            return List.of();
        }
        if (!errores.isEmpty()) {
            throw errorDeAutoridad("FEParamGetPtosVenta", errores);
        }
        if (respuesta.getResultGet() == null) {
            return List.of();
        }
        return respuesta.getResultGet().getPtoVenta().stream()
                .filter(Objects::nonNull)
                .map(WsfeSoapClient::puntoVenta)
                .toList();
    }

    private static PuntoVentaAutoridad puntoVenta(PtoVenta punto) {
        return new PuntoVentaAutoridad(punto.getNro(), punto.getEmisionTipo(),
                "S".equalsIgnoreCase(punto.getBloqueado()), fechaBaja(punto.getFchBaja()));
    }

    /** La autoridad fiscal informa "NULL" cuando el punto de venta no tiene baja. */
    private static LocalDate fechaBaja(String valor) {
        if (valor == null || valor.isBlank() || valor.trim().equalsIgnoreCase("NULL")) {
            return null;
        }
        try {
            return WsfeMapper.fecha(valor);
        } catch (DateTimeParseException e) {
            throw new FacturacionAutoridadException(RESPUESTA_INVALIDA, List.of(),
                    "WSFE informó una fecha de baja inválida", e);
        }
    }

    /**
     * @param pudoEmitir true solo para FECAESolicitar: si la llamada falla sin respuesta de la autoridad fiscal,
     *     el comprobante pudo haberse autorizado igual
     */
    private <T> T invocar(Ambiente ambiente, String operacion, Object pedido, Class<T> tipoRespuesta, boolean pudoEmitir) {
        try {
            Object respuesta = template.marshalSendAndReceive(
                    properties.endpoint(ambiente).toString(), pedido, new SoapActionCallback(SOAP_ACTION + operacion));
            if (!tipoRespuesta.isInstance(respuesta)) {
                throw new FacturacionAutoridadException(pudoEmitir ? RESULTADO_INCIERTO : RESPUESTA_INVALIDA,
                        "WSFE devolvió una respuesta inesperada en " + operacion);
            }
            return tipoRespuesta.cast(respuesta);
        } catch (SoapFaultClientException e) {
            throw new FacturacionAutoridadException(pudoEmitir ? RESULTADO_INCIERTO : SOLICITUD_RECHAZADA, List.of(),
                    "WSFE devolvió un SOAP fault en " + operacion, e);
        } catch (WebServiceIOException e) {
            throw new FacturacionAutoridadException(pudoEmitir ? RESULTADO_INCIERTO : AUTORIDAD_NO_DISPONIBLE, List.of(),
                    "No se pudo completar la llamada a WSFE en " + operacion, e);
        } catch (WebServiceException | XmlMappingException e) {
            throw new FacturacionAutoridadException(pudoEmitir ? RESULTADO_INCIERTO : RESPUESTA_INVALIDA, List.of(),
                    "No se pudo interpretar la respuesta de WSFE en " + operacion, e);
        }
    }

    private static FacturacionAutoridadException errorDeAutoridad(String operacion, List<MensajeAutoridad> errores) {
        return errorDeInfraestructura(operacion, errores).orElseGet(() -> new FacturacionAutoridadException(
                SOLICITUD_RECHAZADA, errores, "WSFE rechazó " + operacion, null));
    }

    /** Códigos de la tabla de errores de infraestructura del manual de WSFEv1. */
    private static Optional<FacturacionAutoridadException> errorDeInfraestructura(
            String operacion, List<MensajeAutoridad> errores) {
        if (errores.stream().anyMatch(e -> e.codigo() >= 500 && e.codigo() <= 502)) {
            return Optional.of(new FacturacionAutoridadException(AUTORIDAD_NO_DISPONIBLE, errores,
                    "WSFE informó un error interno en " + operacion, null));
        }
        if (errores.stream().anyMatch(e -> e.codigo() == 600 || e.codigo() == 601)) {
            return Optional.of(new FacturacionAutoridadException(AUTENTICACION_RECHAZADA, errores,
                    "WSFE no aceptó el ticket de acceso o el CUIT en " + operacion, null));
        }
        return Optional.empty();
    }
}
