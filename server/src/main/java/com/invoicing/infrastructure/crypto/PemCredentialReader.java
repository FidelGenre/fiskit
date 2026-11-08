package com.invoicing.infrastructure.crypto;

import com.invoicing.domain.message.Message;
import static com.invoicing.application.port.out.AuthorityAuthenticationException.Reason.INVALID_CREDENTIAL;

import com.invoicing.application.port.out.AuthorityAuthenticationException;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.cert.CertificateException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.util.Date;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.PEMEncryptedKeyPair;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.pkcs.PKCS8EncryptedPrivateKeyInfo;
import org.springframework.stereotype.Component;

/** Reads and validates an X.509 certificate and RSA private key pair, in PEM. */
@Component
public class PemCredentialReader {

    /** Own instance: avoids registering BouncyCastle globally in the JVM. */
    public static final Provider BOUNCY_CASTLE = new BouncyCastleProvider();

    private final Clock clock;

    public PemCredentialReader(Clock clock) {
        this.clock = clock;
    }

    public CertificatePair read(byte[] certificatePem, byte[] privateKeyPem) {
        X509Certificate certificate = readCertificate(certificatePem);
        validateValidity(certificate);
        PrivateKey key = readPrivateKey(privateKeyPem);
        validateMatch(certificate, key);
        return new CertificatePair(certificate, key);
    }

    X509Certificate readCertificate(byte[] pem) {
        try (PEMParser parser = parser(pem)) {
            Object object;
            while ((object = parser.readObject()) != null) {
                if (object instanceof X509CertificateHolder holder) {
                    return new JcaX509CertificateConverter().setProvider(BOUNCY_CASTLE).getCertificate(holder);
                }
            }
        } catch (IOException | CertificateException | RuntimeException e) {
            throw invalid(Message.of("pem.certificate.invalid"), e);
        }
        throw invalid(Message.of("pem.certificate.missing"), null);
    }

    void validateValidity(X509Certificate certificate) {
        try {
            certificate.checkValidity(Date.from(clock.instant()));
        } catch (CertificateExpiredException e) {
            throw invalid(Message.of("pem.certificate.expired", certificate.getNotAfter().toInstant()), e);
        } catch (CertificateNotYetValidException e) {
            throw invalid(Message.of("pem.certificate.notYetValid", certificate.getNotBefore().toInstant()), e);
        }
    }

    PrivateKey readPrivateKey(byte[] pem) {
        JcaPEMKeyConverter converter = new JcaPEMKeyConverter().setProvider(BOUNCY_CASTLE);
        try (PEMParser parser = parser(pem)) {
            Object object;
            while ((object = parser.readObject()) != null) {
                if (object instanceof PEMKeyPair pair) {
                    return converter.getKeyPair(pair).getPrivate();
                }
                if (object instanceof PrivateKeyInfo info) {
                    return converter.getPrivateKey(info);
                }
                if (object instanceof PEMEncryptedKeyPair || object instanceof PKCS8EncryptedPrivateKeyInfo) {
                    throw invalid(Message.of("pem.key.passphrase"), null);
                }
            }
        } catch (AuthorityAuthenticationException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            // The cause is not included: its message could contain part of the key
            throw invalid(Message.of("pem.key.invalid"), null);
        }
        throw invalid(Message.of("pem.key.missing"), null);
    }

    void validateMatch(X509Certificate certificate, PrivateKey key) {
        if (!(certificate.getPublicKey() instanceof RSAPublicKey publicKey)
                || !(key instanceof RSAPrivateKey privateKey)) {
            throw invalid(Message.of("pem.rsaRequired"), null);
        }
        if (!publicKey.getModulus().equals(privateKey.getModulus())) {
            throw invalid(Message.of("pem.key.mismatch"), null);
        }
    }

    private PEMParser parser(byte[] pem) {
        return new PEMParser(new StringReader(new String(pem, StandardCharsets.UTF_8)));
    }

    private AuthorityAuthenticationException invalid(Message message, Throwable cause) {
        return new AuthorityAuthenticationException(INVALID_CREDENTIAL, message, cause);
    }

    public record CertificatePair(X509Certificate certificate, PrivateKey privateKey) {
        @Override
        public String toString() {
            return "ParCertificado[" + certificate.getSubjectX500Principal() + "]";
        }
    }
}
