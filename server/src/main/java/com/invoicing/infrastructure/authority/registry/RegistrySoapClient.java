package com.invoicing.infrastructure.authority.registry;

import static com.invoicing.application.port.out.AuthorityInvoicingException.Reason.AUTHORITY_UNAVAILABLE;
import static com.invoicing.application.port.out.AuthorityInvoicingException.Reason.INVALID_RESPONSE;
import static com.invoicing.application.port.out.AuthorityInvoicingException.Reason.REQUEST_REJECTED;

import com.invoicing.application.port.out.AuthorityInvoicingException;
import com.invoicing.application.port.out.TaxpayerRegistryPort;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.invoice.Taxpayer;
import com.invoicing.domain.message.Message;
import com.invoicing.infrastructure.authority.registry.generated.DatosGenerales;
import com.invoicing.infrastructure.authority.registry.generated.Domicilio;
import com.invoicing.infrastructure.authority.registry.generated.GetPersonaV2;
import com.invoicing.infrastructure.authority.registry.generated.GetPersonaV2Response;
import com.invoicing.infrastructure.authority.registry.generated.Impuesto;
import com.invoicing.infrastructure.authority.registry.generated.ObjectFactory;
import com.invoicing.infrastructure.authority.registry.generated.PersonaReturn;
import jakarta.xml.bind.JAXBElement;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.oxm.XmlMappingException;
import org.springframework.stereotype.Component;
import org.springframework.ws.WebServiceException;
import org.springframework.ws.client.WebServiceIOException;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.SoapFaultClientException;

/** SOAP client of the registry (constancia de inscripción, getPersona_v2). */
@Component
public class RegistrySoapClient implements TaxpayerRegistryPort {

    /** Tax ids in the registry: VAT and VAT exempt. */
    static final int VAT = 30;
    static final int VAT_EXEMPT = 32;

    private final WebServiceTemplate template;
    private final RegistryProperties properties;
    private final ObjectFactory factory = new ObjectFactory();

    public RegistrySoapClient(@Qualifier("registryWebServiceTemplate") WebServiceTemplate template,
            RegistryProperties properties) {
        this.template = template;
        this.properties = properties;
    }

    @Override
    public Optional<Taxpayer> find(AccessTicket ticket, DecryptedCredential credential, long cuit) {
        GetPersonaV2 request = new GetPersonaV2();
        request.setToken(ticket.token());
        request.setSign(ticket.sign());
        request.setCuitRepresentada(credential.cuit());
        request.setIdPersona(cuit);
        try {
            Object response = template.marshalSendAndReceive(properties.endpoint(credential.environment()).toString(),
                    factory.createGetPersonaV2(request));
            Object value = response instanceof JAXBElement<?> element ? element.getValue() : response;
            if (!(value instanceof GetPersonaV2Response result) || result.getPersonaReturn() == null) {
                throw new AuthorityInvoicingException(INVALID_RESPONSE,
                        Message.of("wsfe.response.unexpected", "getPersona_v2"));
            }
            return Optional.of(toTaxpayer(cuit, result.getPersonaReturn()));
        } catch (SoapFaultClientException e) {
            // "No existe persona con ese Id": the CUIT is not in the registry
            String fault = e.getFaultStringOrReason() == null ? "" : e.getFaultStringOrReason().toLowerCase(Locale.ROOT);
            if (fault.contains("no existe") || fault.contains("inexistente")) {
                return Optional.empty();
            }
            throw new AuthorityInvoicingException(REQUEST_REJECTED, List.of(),
                    Message.of("wsfe.soapFault", "getPersona_v2"), e);
        } catch (WebServiceIOException e) {
            throw new AuthorityInvoicingException(AUTHORITY_UNAVAILABLE, List.of(),
                    Message.of("wsfe.callFailed", "getPersona_v2"), e);
        } catch (WebServiceException | XmlMappingException e) {
            throw new AuthorityInvoicingException(INVALID_RESPONSE, List.of(),
                    Message.of("wsfe.response.unreadable", "getPersona_v2"), e);
        }
    }

    static Taxpayer toTaxpayer(long cuit, PersonaReturn persona) {
        DatosGenerales general = persona.getDatosGenerales();
        String name = null;
        boolean legal = false;
        boolean active = true;
        Taxpayer.Address address = null;
        if (general != null) {
            legal = "JURIDICA".equalsIgnoreCase(general.getTipoPersona());
            name = general.getRazonSocial() != null && !general.getRazonSocial().isBlank() ? general.getRazonSocial()
                    : join(general.getApellido(), general.getNombre());
            active = general.getEstadoClave() == null || "ACTIVO".equalsIgnoreCase(general.getEstadoClave());
            Domicilio fiscal = general.getDomicilioFiscal();
            if (fiscal != null) {
                address = new Taxpayer.Address(fiscal.getDireccion(), fiscal.getLocalidad(),
                        fiscal.getDescripcionProvincia(), fiscal.getCodPostal());
            }
        } else if (persona.getErrorConstancia() != null) {
            name = join(persona.getErrorConstancia().getApellido(), persona.getErrorConstancia().getNombre());
        }

        String category = null;
        Taxpayer.VatCondition condition = Taxpayer.VatCondition.NOT_REGISTERED;
        if (persona.getDatosMonotributo() != null) {
            condition = Taxpayer.VatCondition.MONOTRIBUTO;
            if (persona.getDatosMonotributo().getCategoriaMonotributo() != null) {
                category = persona.getDatosMonotributo().getCategoriaMonotributo().getDescripcionCategoria();
            }
        } else if (persona.getDatosRegimenGeneral() != null) {
            List<Integer> taxes = Stream.ofNullable(persona.getDatosRegimenGeneral().getImpuesto())
                    .flatMap(List::stream)
                    // Active taxes come as "AC" (or "ACTIVO"); dropped ones as "BD" (baja definitiva) or "BAJA"
                    .filter(tax -> tax.getEstadoImpuesto() == null || !tax.getEstadoImpuesto().toUpperCase(Locale.ROOT).startsWith("B"))
                    .map(Impuesto::getIdImpuesto)
                    .toList();
            if (taxes.contains(VAT)) {
                condition = Taxpayer.VatCondition.REGISTERED;
            } else if (taxes.contains(VAT_EXEMPT)) {
                condition = Taxpayer.VatCondition.EXEMPT;
            }
        }
        return new Taxpayer(cuit, name, legal, active, condition, address, category);
    }

    private static String join(String lastName, String firstName) {
        return Stream.of(lastName, firstName)
                .filter(part -> part != null && !part.isBlank())
                .reduce((a, b) -> a + " " + b)
                .orElse(null);
    }
}
