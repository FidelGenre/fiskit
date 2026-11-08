package com.facturacion.infrastructure.autoridad.wsaa;

import static com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo.AUTORIDAD_NO_DISPONIBLE;
import static com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo.CREDENCIAL_INVALIDA;
import static com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo.RESPUESTA_INVALIDA;
import static com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo.SERVICIO_NO_AUTORIZADO;
import static com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo.SOLICITUD_RECHAZADA;
import static com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo.TICKET_YA_EMITIDO;

import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.infrastructure.autoridad.wsaa.generated.LoginCms;
import com.facturacion.infrastructure.autoridad.wsaa.generated.LoginCmsResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.oxm.XmlMappingException;
import org.springframework.stereotype.Component;
import org.springframework.ws.WebServiceException;
import org.springframework.ws.client.WebServiceIOException;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.SoapFaultClientException;

/** Invoca la operación loginCms de WSAA y traduce sus errores a los del puerto. */
@Component
public class WsaaSoapClient {

    private final WebServiceTemplate template;
    private final WsaaProperties properties;

    public WsaaSoapClient(
            @Qualifier("wsaaWebServiceTemplate") WebServiceTemplate template, WsaaProperties properties) {
        this.template = template;
        this.properties = properties;
    }

    /** @return el XML loginTicketResponse que la autoridad fiscal devuelve como texto */
    public String loginCms(Ambiente ambiente, String cmsBase64) {
        LoginCms pedido = new LoginCms();
        pedido.setIn0(cmsBase64);
        try {
            Object respuesta = template.marshalSendAndReceive(properties.endpoint(ambiente).toString(), pedido);
            if (respuesta instanceof LoginCmsResponse ok && ok.getLoginCmsReturn() != null) {
                return ok.getLoginCmsReturn();
            }
            throw new AutenticacionAutoridadException(RESPUESTA_INVALIDA, "WSAA devolvió una respuesta vacía");
        } catch (SoapFaultClientException e) {
            String codigo = e.getFaultCode().getLocalPart();
            throw new AutenticacionAutoridadException(
                    motivoDe(codigo), codigo, "WSAA rechazó el pedido: " + e.getFaultStringOrReason(), e);
        } catch (WebServiceIOException e) {
            throw new AutenticacionAutoridadException(AUTORIDAD_NO_DISPONIBLE, "No se pudo conectar con WSAA", e);
        } catch (WebServiceException | XmlMappingException e) {
            throw new AutenticacionAutoridadException(RESPUESTA_INVALIDA, "No se pudo interpretar la respuesta de WSAA", e);
        }
    }

    /** Clasifica los códigos de la tabla de errores de la especificación técnica de WSAA. */
    private static Motivo motivoDe(String codigo) {
        if (codigo.equals("coe.notAuthorized")) {
            return SERVICIO_NO_AUTORIZADO;
        }
        if (codigo.equals("coe.alreadyAuthenticated")) {
            return TICKET_YA_EMITIDO;
        }
        if (codigo.startsWith("cms.")) {
            return CREDENCIAL_INVALIDA;
        }
        if (codigo.startsWith("wsaa.") || codigo.equals("wsn.unavailable")) {
            return AUTORIDAD_NO_DISPONIBLE;
        }
        return SOLICITUD_RECHAZADA;
    }
}
