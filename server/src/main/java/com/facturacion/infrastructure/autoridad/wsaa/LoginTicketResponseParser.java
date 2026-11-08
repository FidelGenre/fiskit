package com.facturacion.infrastructure.autoridad.wsaa;

import static com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo.RESPUESTA_INVALIDA;

import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.domain.certificado.TicketAcceso;
import java.io.IOException;
import java.io.StringReader;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/** Extrae el ticket de acceso del XML loginTicketResponse. */
@Component
public class LoginTicketResponseParser {

    public TicketAcceso parsear(String xml) {
        try {
            Element raiz = leerDocumento(xml).getDocumentElement();
            if (!"loginTicketResponse".equals(raiz.getNodeName())) {
                throw invalida("WSAA devolvió un documento inesperado", null);
            }
            return new TicketAcceso(
                    texto(raiz, "token"),
                    texto(raiz, "sign"),
                    OffsetDateTime.parse(texto(raiz, "generationTime")).toInstant(),
                    OffsetDateTime.parse(texto(raiz, "expirationTime")).toInstant());
        } catch (SAXException | IOException | ParserConfigurationException e) {
            throw invalida("El ticket de WSAA no es un XML válido", e);
        } catch (DateTimeParseException | IllegalArgumentException e) {
            // La causa se omite: podría incluir contenido del ticket
            throw invalida("El ticket de WSAA tiene datos inválidos", null);
        }
    }

    private Document leerDocumento(String xml) throws ParserConfigurationException, SAXException, IOException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        // Protección contra XXE: el XML viene de la red y no necesita DTD
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setErrorHandler(null);
        return builder.parse(new InputSource(new StringReader(xml)));
    }

    private String texto(Element raiz, String etiqueta) {
        var nodos = raiz.getElementsByTagName(etiqueta);
        if (nodos.getLength() != 1) {
            throw invalida("Al ticket de WSAA le falta el campo " + etiqueta, null);
        }
        return nodos.item(0).getTextContent().trim();
    }

    private AutenticacionAutoridadException invalida(String mensaje, Throwable causa) {
        return new AutenticacionAutoridadException(RESPUESTA_INVALIDA, mensaje, causa);
    }
}
