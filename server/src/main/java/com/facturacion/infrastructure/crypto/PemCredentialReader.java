package com.facturacion.infrastructure.crypto;

import static com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo.CREDENCIAL_INVALIDA;

import com.facturacion.application.port.out.AutenticacionAutoridadException;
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

/** Lee y valida el par certificado X.509 y clave privada RSA, en PEM. */
@Component
public class PemCredentialReader {

    /** Instancia propia: evita registrar BouncyCastle de forma global en la JVM. */
    public static final Provider BOUNCY_CASTLE = new BouncyCastleProvider();

    private final Clock clock;

    public PemCredentialReader(Clock clock) {
        this.clock = clock;
    }

    public ParCertificado leer(byte[] certificadoPem, byte[] clavePrivadaPem) {
        X509Certificate certificado = leerCertificado(certificadoPem);
        validarVigencia(certificado);
        PrivateKey clave = leerClavePrivada(clavePrivadaPem);
        validarQueCorrespondan(certificado, clave);
        return new ParCertificado(certificado, clave);
    }

    X509Certificate leerCertificado(byte[] pem) {
        try (PEMParser parser = parser(pem)) {
            Object objeto;
            while ((objeto = parser.readObject()) != null) {
                if (objeto instanceof X509CertificateHolder holder) {
                    return new JcaX509CertificateConverter().setProvider(BOUNCY_CASTLE).getCertificate(holder);
                }
            }
        } catch (IOException | CertificateException | RuntimeException e) {
            throw invalida("El certificado no es un PEM X.509 válido", e);
        }
        throw invalida("El archivo no contiene un certificado X.509", null);
    }

    void validarVigencia(X509Certificate certificado) {
        try {
            certificado.checkValidity(Date.from(clock.instant()));
        } catch (CertificateExpiredException e) {
            throw invalida("El certificado venció el " + certificado.getNotAfter().toInstant(), e);
        } catch (CertificateNotYetValidException e) {
            throw invalida("El certificado es válido desde el " + certificado.getNotBefore().toInstant(), e);
        }
    }

    PrivateKey leerClavePrivada(byte[] pem) {
        JcaPEMKeyConverter conversor = new JcaPEMKeyConverter().setProvider(BOUNCY_CASTLE);
        try (PEMParser parser = parser(pem)) {
            Object objeto;
            while ((objeto = parser.readObject()) != null) {
                if (objeto instanceof PEMKeyPair par) {
                    return conversor.getKeyPair(par).getPrivate();
                }
                if (objeto instanceof PrivateKeyInfo info) {
                    return conversor.getPrivateKey(info);
                }
                if (objeto instanceof PEMEncryptedKeyPair || objeto instanceof PKCS8EncryptedPrivateKeyInfo) {
                    throw invalida("La clave privada tiene passphrase; debe subirse sin ella", null);
                }
            }
        } catch (AutenticacionAutoridadException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            // No se incluye la causa: su mensaje podría contener parte de la clave
            throw invalida("La clave privada no es un PEM válido", null);
        }
        throw invalida("El archivo no contiene una clave privada", null);
    }

    void validarQueCorrespondan(X509Certificate certificado, PrivateKey clave) {
        if (!(certificado.getPublicKey() instanceof RSAPublicKey publica)
                || !(clave instanceof RSAPrivateKey privada)) {
            throw invalida("La autoridad fiscal requiere certificado y clave RSA", null);
        }
        if (!publica.getModulus().equals(privada.getModulus())) {
            throw invalida("La clave privada no corresponde al certificado", null);
        }
    }

    private PEMParser parser(byte[] pem) {
        return new PEMParser(new StringReader(new String(pem, StandardCharsets.UTF_8)));
    }

    private AutenticacionAutoridadException invalida(String mensaje, Throwable causa) {
        return new AutenticacionAutoridadException(CREDENCIAL_INVALIDA, mensaje, causa);
    }

    public record ParCertificado(X509Certificate certificado, PrivateKey clavePrivada) {
        @Override
        public String toString() {
            return "ParCertificado[" + certificado.getSubjectX500Principal() + "]";
        }
    }
}
