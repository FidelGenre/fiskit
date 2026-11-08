package com.invoicing.infrastructure.authority.wsaa;

import com.invoicing.domain.message.Message;
import static com.invoicing.application.port.out.AuthorityAuthenticationException.Reason.INVALID_RESPONSE;

import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.domain.certificate.AccessTicket;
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

/** Extracts the access ticket from the loginTicketResponse XML. */
@Component
public class LoginTicketResponseParser {

    public AccessTicket parse(String xml) {
        try {
            Element root = readDocument(xml).getDocumentElement();
            if (!"loginTicketResponse".equals(root.getNodeName())) {
                throw invalid(Message.of("wsaa.response.unexpectedDocument"), null);
            }
            return new AccessTicket(
                    text(root, "token"),
                    text(root, "sign"),
                    OffsetDateTime.parse(text(root, "generationTime")).toInstant(),
                    OffsetDateTime.parse(text(root, "expirationTime")).toInstant());
        } catch (SAXException | IOException | ParserConfigurationException e) {
            throw invalid(Message.of("wsaa.ticket.invalidXml"), e);
        } catch (DateTimeParseException | IllegalArgumentException e) {
            // The cause is omitted: it could include ticket content
            throw invalid(Message.of("wsaa.ticket.invalidData"), null);
        }
    }

    private Document readDocument(String xml) throws ParserConfigurationException, SAXException, IOException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        // XXE protection: the XML comes from the network and needs no DTD
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setErrorHandler(null);
        return builder.parse(new InputSource(new StringReader(xml)));
    }

    private String text(Element root, String label) {
        var nodes = root.getElementsByTagName(label);
        if (nodes.getLength() != 1) {
            throw invalid(Message.of("wsaa.ticket.missingField", label), null);
        }
        return nodes.item(0).getTextContent().trim();
    }

    private AuthorityAuthenticationException invalid(Message message, Throwable cause) {
        return new AuthorityAuthenticationException(INVALID_RESPONSE, message, cause);
    }
}
