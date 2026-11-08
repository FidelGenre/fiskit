package com.invoicing.infrastructure.authority.wsfe;

import static com.invoicing.application.port.out.AuthorityInvoicingException.Reason.AUTHORITY_UNAVAILABLE;
import static com.invoicing.application.port.out.AuthorityInvoicingException.Reason.AUTHENTICATION_REJECTED;
import static com.invoicing.application.port.out.AuthorityInvoicingException.Reason.INVALID_RESPONSE;
import static com.invoicing.application.port.out.AuthorityInvoicingException.Reason.UNCERTAIN_RESULT;
import static com.invoicing.application.port.out.AuthorityInvoicingException.Reason.REQUEST_REJECTED;

import com.invoicing.application.port.out.AuthorityInvoicingException;
import com.invoicing.application.port.out.AuthorityInvoicingPort;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.infrastructure.authority.wsfe.generated.FECAEDetResponse;
import com.invoicing.infrastructure.authority.wsfe.generated.FECAEResponse;
import com.invoicing.infrastructure.authority.wsfe.generated.FECAESolicitar;
import com.invoicing.infrastructure.authority.wsfe.generated.FECAESolicitarResponse;
import com.invoicing.infrastructure.authority.wsfe.generated.FECompConsultaReq;
import com.invoicing.infrastructure.authority.wsfe.generated.FECompConsultaResponse;
import com.invoicing.infrastructure.authority.wsfe.generated.FECompConsultar;
import com.invoicing.infrastructure.authority.wsfe.generated.FECompConsultarResponse;
import com.invoicing.infrastructure.authority.wsfe.generated.FECompUltimoAutorizado;
import com.invoicing.infrastructure.authority.wsfe.generated.FECompUltimoAutorizadoResponse;
import com.invoicing.infrastructure.authority.wsfe.generated.FEParamGetPtosVenta;
import com.invoicing.infrastructure.authority.wsfe.generated.FEParamGetPtosVentaResponse;
import com.invoicing.infrastructure.authority.wsfe.generated.FEPtoVentaResponse;
import com.invoicing.infrastructure.authority.wsfe.generated.FERecuperaLastCbteResponse;
import com.invoicing.infrastructure.authority.wsfe.generated.PtoVenta;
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
 * WSFEv1 SOAP client. Translates every transport, SOAP or tax authority error into
 * {@link AuthorityInvoicingException} or a structured rejection; nothing SOAP-related leaves this class.
 */
@Component
public class WsfeSoapClient implements AuthorityInvoicingPort {

    private static final String SOAP_ACTION = "http://ar.gov.afip.dif.FEV1/";
    /** "No existen datos en nuestros registros" (no data in our records), per the WSFEv1 manual's error table. */
    private static final int NO_DATA = 602;

    private final WebServiceTemplate template;
    private final WsfeProperties properties;

    public WsfeSoapClient(
            @Qualifier("wsfeWebServiceTemplate") WebServiceTemplate template, WsfeProperties properties) {
        this.template = template;
        this.properties = properties;
    }

    @Override
    public long lastAuthorized(
            AccessTicket ticket, DecryptedCredential credential, int pointOfSale, VoucherKind type) {
        FECompUltimoAutorizado payload = new FECompUltimoAutorizado();
        payload.setAuth(WsfeMapper.auth(ticket, credential));
        payload.setPtoVta(pointOfSale);
        payload.setCbteTipo(type.code());

        FERecuperaLastCbteResponse response = invoke(credential.environment(), "FECompUltimoAutorizado", payload,
                FECompUltimoAutorizadoResponse.class, false)
                .getFECompUltimoAutorizadoResult();
        if (response == null) {
            throw new AuthorityInvoicingException(INVALID_RESPONSE, "WSFE devolvió una respuesta vacía");
        }
        List<AuthorityMessage> errors = WsfeMapper.errors(response.getErrors());
        if (!errors.isEmpty()) {
            throw authorityError("FECompUltimoAutorizado", errors);
        }
        return response.getCbteNro();
    }

    @Override
    public CaeResponse requestCae(
            AccessTicket ticket, DecryptedCredential credential, InvoiceData data, long number) {
        FECAESolicitar payload = new FECAESolicitar();
        payload.setAuth(WsfeMapper.auth(ticket, credential));
        payload.setFeCAEReq(WsfeMapper.caeRequest(data, number));

        FECAEResponse response = invoke(credential.environment(), "FECAESolicitar", payload,
                FECAESolicitarResponse.class, true)
                .getFECAESolicitarResult();
        if (response == null) {
            throw new AuthorityInvoicingException(UNCERTAIN_RESULT, "WSFE devolvió una respuesta vacía al pedir el CAE");
        }

        List<AuthorityMessage> errors = WsfeMapper.errors(response.getErrors());
        Optional<AuthorityInvoicingException> infrastructure = infrastructureError("FECAESolicitar", errors);
        if (infrastructure.isPresent()) {
            throw infrastructure.get();
        }

        FECAEDetResponse detail = response.getFeDetResp() == null || response.getFeDetResp().getFECAEDetResponse().isEmpty()
                ? null
                : response.getFeDetResp().getFECAEDetResponse().getFirst();
        if (detail == null) {
            if (errors.isEmpty()) {
                throw new AuthorityInvoicingException(UNCERTAIN_RESULT, "WSFE no informó el resultado del comprobante");
            }
            return new CaeResponse(false, null, null, List.of(), errors);
        }

        List<AuthorityMessage> observations = WsfeMapper.observations(detail.getObservaciones());
        if (!"A".equals(detail.getResultado())) {
            return new CaeResponse(false, null, null, observations, errors);
        }
        try {
            if (detail.getCAE() == null || detail.getCAE().isBlank() || detail.getCbteDesde() != number) {
                throw new AuthorityInvoicingException(UNCERTAIN_RESULT,
                        "WSFE aprobó el comprobante sin CAE o con otro número");
            }
            return new CaeResponse(true, detail.getCAE().trim(), WsfeMapper.date(detail.getCAEFchVto()),
                    observations, errors);
        } catch (DateTimeParseException e) {
            throw new AuthorityInvoicingException(UNCERTAIN_RESULT, List.of(),
                    "WSFE informó un vencimiento de CAE inválido", e);
        }
    }

    @Override
    public Optional<RegisteredVoucher> query(AccessTicket ticket, DecryptedCredential credential,
            int pointOfSale, VoucherKind type, long number) {
        FECompConsultaReq query = new FECompConsultaReq();
        query.setPtoVta(pointOfSale);
        query.setCbteTipo(type.code());
        query.setCbteNro(number);
        FECompConsultar payload = new FECompConsultar();
        payload.setAuth(WsfeMapper.auth(ticket, credential));
        payload.setFeCompConsReq(query);

        FECompConsultaResponse response = invoke(credential.environment(), "FECompConsultar", payload,
                FECompConsultarResponse.class, false)
                .getFECompConsultarResult();
        if (response == null) {
            throw new AuthorityInvoicingException(INVALID_RESPONSE, "WSFE devolvió una respuesta vacía");
        }
        List<AuthorityMessage> errors = WsfeMapper.errors(response.getErrors());
        if (errors.stream().anyMatch(e -> e.code() == NO_DATA)) {
            return Optional.empty();
        }
        if (!errors.isEmpty()) {
            throw authorityError("FECompConsultar", errors);
        }
        if (response.getResultGet() == null || !"A".equals(response.getResultGet().getResultado())) {
            return Optional.empty();
        }
        try {
            return Optional.of(WsfeMapper.voucher(response.getResultGet()));
        } catch (DateTimeParseException e) {
            throw new AuthorityInvoicingException(INVALID_RESPONSE, List.of(), "WSFE devolvió fechas inválidas", e);
        }
    }

    @Override
    public List<AuthorityPointOfSale> pointsOfSale(AccessTicket ticket, DecryptedCredential credential) {
        FEParamGetPtosVenta payload = new FEParamGetPtosVenta();
        payload.setAuth(WsfeMapper.auth(ticket, credential));

        FEPtoVentaResponse response = invoke(credential.environment(), "FEParamGetPtosVenta", payload,
                FEParamGetPtosVentaResponse.class, false)
                .getFEParamGetPtosVentaResult();
        if (response == null) {
            throw new AuthorityInvoicingException(INVALID_RESPONSE, "WSFE devolvió una respuesta vacía");
        }
        List<AuthorityMessage> errors = WsfeMapper.errors(response.getErrors());
        if (errors.stream().anyMatch(e -> e.code() == NO_DATA)) {
            return List.of();
        }
        if (!errors.isEmpty()) {
            throw authorityError("FEParamGetPtosVenta", errors);
        }
        if (response.getResultGet() == null) {
            return List.of();
        }
        return response.getResultGet().getPtoVenta().stream()
                .filter(Objects::nonNull)
                .map(WsfeSoapClient::pointOfSale)
                .toList();
    }

    private static AuthorityPointOfSale pointOfSale(PtoVenta point) {
        return new AuthorityPointOfSale(point.getNro(), point.getEmisionTipo(),
                "S".equalsIgnoreCase(point.getBloqueado()), droppedOn(point.getFchBaja()));
    }

    /** The tax authority reports "NULL" when the point of sale has not been dropped. */
    private static LocalDate droppedOn(String value) {
        if (value == null || value.isBlank() || value.trim().equalsIgnoreCase("NULL")) {
            return null;
        }
        try {
            return WsfeMapper.date(value);
        } catch (DateTimeParseException e) {
            throw new AuthorityInvoicingException(INVALID_RESPONSE, List.of(),
                    "WSFE informó una fecha de baja inválida", e);
        }
    }

    /**
     * @param mayHaveIssued true only for FECAESolicitar: if the call fails without a tax authority response,
     *     the voucher may have been authorized anyway
     */
    private <T> T invoke(Environment environment, String operation, Object payload, Class<T> responseType, boolean mayHaveIssued) {
        try {
            Object response = template.marshalSendAndReceive(
                    properties.endpoint(environment).toString(), payload, new SoapActionCallback(SOAP_ACTION + operation));
            if (!responseType.isInstance(response)) {
                throw new AuthorityInvoicingException(mayHaveIssued ? UNCERTAIN_RESULT : INVALID_RESPONSE,
                        "WSFE devolvió una respuesta inesperada en " + operation);
            }
            return responseType.cast(response);
        } catch (SoapFaultClientException e) {
            throw new AuthorityInvoicingException(mayHaveIssued ? UNCERTAIN_RESULT : REQUEST_REJECTED, List.of(),
                    "WSFE devolvió un SOAP fault en " + operation, e);
        } catch (WebServiceIOException e) {
            throw new AuthorityInvoicingException(mayHaveIssued ? UNCERTAIN_RESULT : AUTHORITY_UNAVAILABLE, List.of(),
                    "No se pudo completar la llamada a WSFE en " + operation, e);
        } catch (WebServiceException | XmlMappingException e) {
            throw new AuthorityInvoicingException(mayHaveIssued ? UNCERTAIN_RESULT : INVALID_RESPONSE, List.of(),
                    "No se pudo interpretar la respuesta de WSFE en " + operation, e);
        }
    }

    private static AuthorityInvoicingException authorityError(String operation, List<AuthorityMessage> errors) {
        return infrastructureError(operation, errors).orElseGet(() -> new AuthorityInvoicingException(
                REQUEST_REJECTED, errors, "WSFE rechazó " + operation, null));
    }

    /** Codes from the infrastructure error table in the WSFEv1 manual. */
    private static Optional<AuthorityInvoicingException> infrastructureError(
            String operation, List<AuthorityMessage> errors) {
        if (errors.stream().anyMatch(e -> e.code() >= 500 && e.code() <= 502)) {
            return Optional.of(new AuthorityInvoicingException(AUTHORITY_UNAVAILABLE, errors,
                    "WSFE informó un error interno en " + operation, null));
        }
        if (errors.stream().anyMatch(e -> e.code() == 600 || e.code() == 601)) {
            return Optional.of(new AuthorityInvoicingException(AUTHENTICATION_REJECTED, errors,
                    "WSFE no aceptó el ticket de acceso o el CUIT en " + operation, null));
        }
        return Optional.empty();
    }
}
