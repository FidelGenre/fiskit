package com.invoicing.infrastructure.authority.wsaa;

import com.invoicing.domain.message.Message;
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

/** Calls the WSAA loginCms operation and translates its errors into the port's errors. */
@Component
public class WsaaSoapClient {

    private final WebServiceTemplate template;
    private final WsaaProperties properties;

    public WsaaSoapClient(
            @Qualifier("wsaaWebServiceTemplate") WebServiceTemplate template, WsaaProperties properties) {
        this.template = template;
        this.properties = properties;
    }

    /** @return the loginTicketResponse XML the tax authority returns as text */
    public String loginCms(Environment environment, String cmsBase64) {
        LoginCms payload = new LoginCms();
        payload.setIn0(cmsBase64);
        try {
            Object response = template.marshalSendAndReceive(properties.endpoint(environment).toString(), payload);
            if (response instanceof LoginCmsResponse ok && ok.getLoginCmsReturn() != null) {
                return ok.getLoginCmsReturn();
            }
            throw new AuthorityAuthenticationException(INVALID_RESPONSE, Message.of("wsaa.response.empty"));
        } catch (SoapFaultClientException e) {
            String code = e.getFaultCode().getLocalPart();
            throw new AuthorityAuthenticationException(
                    reasonFor(code), code, Message.of("wsaa.rejected", e.getFaultStringOrReason()), e);
        } catch (WebServiceIOException e) {
            throw new AuthorityAuthenticationException(AUTHORITY_UNAVAILABLE, Message.of("wsaa.unreachable"), e);
        } catch (WebServiceException | XmlMappingException e) {
            throw new AuthorityAuthenticationException(INVALID_RESPONSE, Message.of("wsaa.response.unreadable"), e);
        }
    }

    /** Classifies the codes from the error table in the WSAA technical specification. */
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
