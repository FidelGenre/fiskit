package com.invoicing.infrastructure.crypto;

import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.CertificateValidatorPort;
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
public class CertificateValidatorAdapter implements CertificateValidatorPort {

    /** La autoridad fiscal emite certificados con SERIALNUMBER=CUIT 20123456789. */
    private static final Pattern CUIT = Pattern.compile("(\\d{11})");

    private final PemCredentialReader reader;

    public CertificateValidatorAdapter(PemCredentialReader reader) {
        this.reader = reader;
    }

    @Override
    public CertificateInfo validate(byte[] certificatePem, byte[] privateKeyPem) {
        X509Certificate certificate = inField("certificate", () -> reader.readCertificate(certificatePem));
        inField("certificate", () -> {
            reader.validateValidity(certificate);
            return null;
        });
        PrivateKey key = inField("private_key", () -> reader.readPrivateKey(privateKeyPem));
        inField("private_key", () -> {
            reader.validateMatch(certificate, key);
            return null;
        });
        return new CertificateInfo(cuit(certificate), certificate.getNotBefore().toInstant(),
                certificate.getNotAfter().toInstant(), sha256(certificate));
    }

    private static Long cuit(X509Certificate certificate) {
        X500Name subject = X500Name.getInstance(certificate.getSubjectX500Principal().getEncoded());
        for (RDN rdn : subject.getRDNs(BCStyle.SERIALNUMBER)) {
            Matcher number = CUIT.matcher(IETFUtils.valueToString(rdn.getFirst().getValue()));
            if (number.find()) {
                return Long.parseLong(number.group(1));
            }
        }
        return null;
    }

    private static byte[] sha256(X509Certificate certificate) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
        } catch (NoSuchAlgorithmException | CertificateEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static <T> T inField(String field, Supplier<T> step) {
        try {
            return step.get();
        } catch (AuthorityAuthenticationException e) {
            throw new InvalidDataException(field, e.getMessage());
        }
    }
}
