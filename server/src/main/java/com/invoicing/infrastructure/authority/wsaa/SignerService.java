package com.invoicing.infrastructure.authority.wsaa;

import static com.invoicing.application.port.out.AuthorityAuthenticationException.Reason.INVALID_CREDENTIAL;

import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.infrastructure.crypto.PemCredentialReader;
import com.invoicing.infrastructure.crypto.PemCredentialReader.CertificatePair;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateEncodingException;
import java.util.Base64;
import java.util.List;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.CMSException;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.springframework.stereotype.Service;

/** Firma el LoginTicketRequest como CMS SignedData con el contenido incluido. */
@Service
public class SignerService {

    private final PemCredentialReader credentialReader;
    private final String signatureAlgorithm;

    public SignerService(PemCredentialReader credentialReader, WsaaProperties properties) {
        this.credentialReader = credentialReader;
        this.signatureAlgorithm = properties.signatureAlgorithm();
    }

    /** @return el CMS en DER, codificado en Base64, tal como lo espera loginCms */
    public String sign(byte[] certificatePem, byte[] privateKeyPem, String xml) {
        CertificatePair pair = credentialReader.read(certificatePem, privateKeyPem);
        try {
            ContentSigner signer = new JcaContentSignerBuilder(signatureAlgorithm)
                    .setProvider(PemCredentialReader.BOUNCY_CASTLE)
                    .build(pair.privateKey());

            CMSSignedDataGenerator generator = new CMSSignedDataGenerator();
            generator.addSignerInfoGenerator(new JcaSignerInfoGeneratorBuilder(
                    new JcaDigestCalculatorProviderBuilder()
                            .setProvider(PemCredentialReader.BOUNCY_CASTLE)
                            .build())
                    .build(signer, pair.certificate()));
            generator.addCertificates(new JcaCertStore(List.of(pair.certificate())));

            CMSSignedData signed = generator.generate(
                    new CMSProcessableByteArray(xml.getBytes(StandardCharsets.UTF_8)), true);
            return Base64.getEncoder().encodeToString(signed.getEncoded("DER"));
        } catch (OperatorCreationException | CertificateEncodingException | CMSException | IOException e) {
            throw new AuthorityAuthenticationException(INVALID_CREDENTIAL, "No se pudo firmar el pedido de acceso", e);
        }
    }
}
