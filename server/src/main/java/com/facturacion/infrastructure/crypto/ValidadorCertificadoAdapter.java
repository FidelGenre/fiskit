package com.facturacion.infrastructure.crypto;

import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.application.port.out.ValidadorCertificadoPort;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.cert.CertificateEncodingException;
import java.security.cert.X509Certificate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bouncycastle.asn1.x500.RDN;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.asn1.x500.style.IETFUtils;
import org.springframework.stereotype.Component;

@Component
public class ValidadorCertificadoAdapter implements ValidadorCertificadoPort {

    /** La autoridad fiscal emite certificados con SERIALNUMBER=CUIT 20123456789. */
    private static final Pattern CUIT = Pattern.compile("(\\d{11})");

    private final PemCredentialReader reader;

    public ValidadorCertificadoAdapter(PemCredentialReader reader) {
        this.reader = reader;
    }

    @Override
    public CertificadoInfo validar(byte[] certificadoPem, byte[] clavePrivadaPem) {
        X509Certificate certificado = enCampo("certificate", () -> reader.leerCertificado(certificadoPem));
        enCampo("certificate", () -> {
            reader.validarVigencia(certificado);
            return null;
        });
        PrivateKey clave = enCampo("private_key", () -> reader.leerClavePrivada(clavePrivadaPem));
        enCampo("private_key", () -> {
            reader.validarQueCorrespondan(certificado, clave);
            return null;
        });
        return new CertificadoInfo(cuit(certificado), certificado.getNotBefore().toInstant(),
                certificado.getNotAfter().toInstant(), sha256(certificado));
    }

    private static Long cuit(X509Certificate certificado) {
        X500Name sujeto = X500Name.getInstance(certificado.getSubjectX500Principal().getEncoded());
        for (RDN rdn : sujeto.getRDNs(BCStyle.SERIALNUMBER)) {
            Matcher numero = CUIT.matcher(IETFUtils.valueToString(rdn.getFirst().getValue()));
            if (numero.find()) {
                return Long.parseLong(numero.group(1));
            }
        }
        return null;
    }

    private static byte[] sha256(X509Certificate certificado) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(certificado.getEncoded());
        } catch (NoSuchAlgorithmException | CertificateEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static <T> T enCampo(String campo, Supplier<T> paso) {
        try {
            return paso.get();
        } catch (AutenticacionAutoridadException e) {
            throw new DatosInvalidosException(campo, e.getMessage());
        }
    }
}
