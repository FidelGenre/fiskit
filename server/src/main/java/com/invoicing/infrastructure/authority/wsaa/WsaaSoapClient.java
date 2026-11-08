package com.invoicing.infrastructure.authority.wsaa;

import static com.invoicing.application.port.out.AuthorityAuthenticationException.Reason.AUTHORITY_UNAVAILABLE;
import static com.invoicing.application.port.out.AuthorityAuthenticationException.Reason.INVALID_CREDENTIAL;
import static com.invoicing.application.port.out.AuthorityAuthenticationException.Reason.INVALID_RESPONSE;
import static com.invoicing.application.port.out.AuthorityAuthenticationException.Reason.SERVICE_NOT_AUTHORIZED;
import static com.invoicing.application.port.out.AuthorityAuthenticationException.Reason.REQUEST_REJECTED;
import static com.invoicing.application.port.out.AuthorityAuthenticationException.Reason.TICKET_ALREADY_ISSUED;

import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.AuthorityAuthenticationException.Reason;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.infrastructure.authority.wsaa.generated.LoginCms;
import com.invoicing.infrastructure.authority.wsaa.generated.LoginCmsResponse;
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
    public String loginCms(Environment environment, String cmsBase64) {
        LoginCms payload = new LoginCms();
        payload.setIn0(cmsBase64);
        try {
            Object response = template.marshalSendAndReceive(properties.endpoint(environment).toString(), payload);
            if (response instanceof LoginCmsResponse ok && ok.getLoginCmsReturn() != null) {
                return ok.getLoginCmsReturn();
            }
            throw new AuthorityAuthenticationException(INVALID_RESPONSE, "WSAA devolvió una respuesta vacía");
        } catch (SoapFaultClientException e) {
            String code = e.getFaultCode().getLocalPart();
            throw new AuthorityAuthenticationException(
                    reasonFor(code), code, "WSAA rechazó el pedido: " + e.getFaultStringOrReason(), e);
        } catch (WebServiceIOException e) {
            throw new AuthorityAuthenticationException(AUTHORITY_UNAVAILABLE, "No se pudo conectar con WSAA", e);
        } catch (WebServiceException | XmlMappingException e) {
            throw new AuthorityAuthenticationException(INVALID_RESPONSE, "No se pudo interpretar la respuesta de WSAA", e);
        }
    }

    /** Clasifica los códigos de la tabla de errores de la especificación técnica de WSAA. */
    private static Reason reasonFor(String code) {
        if (code.equals("coe.notAuthorized")) {
            return SERVICE_NOT_AUTHORIZED;
        }
        if (code.equals("coe.alreadyAuthenticated")) {
            return TICKET_ALREADY_ISSUED;
        }
        if (code.startsWith("cms.")) {
            return INVALID_CREDENTIAL;
        }
        if (code.startsWith("wsaa.") || code.equals("wsn.unavailable")) {
            return AUTHORITY_UNAVAILABLE;
        }
        return REQUEST_REJECTED;
    }
}
