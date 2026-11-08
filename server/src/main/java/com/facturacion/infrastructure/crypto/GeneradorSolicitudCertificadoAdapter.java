package com.facturacion.infrastructure.crypto;

import com.facturacion.application.port.out.GeneradorSolicitudCertificadoPort;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.X500NameBuilder;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.openssl.jcajce.JcaPKCS8Generator;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequestBuilder;
import org.springframework.stereotype.Component;

/**
 * Genera el par RSA de 2048 bits y el CSR con el sujeto que pide la autoridad fiscal:
 * C=AR, O=razón social, CN=alias, SERIALNUMBER=CUIT nnnnnnnnnnn.
 */
@Component
public class GeneradorSolicitudCertificadoAdapter implements GeneradorSolicitudCertificadoPort {

    private static final int BITS = 2048;

    private final SecureRandom random = new SecureRandom();

    @Override
    public SolicitudGenerada generar(long cuit, String razonSocial, String alias) {
        try {
            KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
            generador.initialize(BITS, random);
            KeyPair par = generador.generateKeyPair();

            X500Name sujeto = new X500NameBuilder(BCStyle.INSTANCE)
                    .addRDN(BCStyle.C, "AR")
                    .addRDN(BCStyle.O, razonSocial)
                    .addRDN(BCStyle.CN, alias)
                    .addRDN(BCStyle.SERIALNUMBER, "CUIT " + cuit)
                    .build();
            PKCS10CertificationRequest csr = new JcaPKCS10CertificationRequestBuilder(sujeto, par.getPublic())
                    .build(new JcaContentSignerBuilder("SHA256withRSA").build(par.getPrivate()));

            return new SolicitudGenerada(pem(csr), pem(new JcaPKCS8Generator(par.getPrivate(), null).generate()));
        } catch (GeneralSecurityException | OperatorCreationException | IOException e) {
            throw new IllegalStateException("No se pudo generar el pedido de certificado", e);
        }
    }

    private static byte[] pem(Object objeto) throws IOException {
        StringWriter texto = new StringWriter();
        try (JcaPEMWriter escritor = new JcaPEMWriter(texto)) {
            escritor.writeObject(objeto);
        }
        return texto.toString().getBytes(StandardCharsets.US_ASCII);
    }
}
