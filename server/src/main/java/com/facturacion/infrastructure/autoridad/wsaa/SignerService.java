package com.facturacion.infrastructure.autoridad.wsaa;

import static com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo.CREDENCIAL_INVALIDA;

import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.infrastructure.crypto.PemCredentialReader;
import com.facturacion.infrastructure.crypto.PemCredentialReader.ParCertificado;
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
    private final String algoritmoFirma;

    public SignerService(PemCredentialReader credentialReader, WsaaProperties properties) {
        this.credentialReader = credentialReader;
        this.algoritmoFirma = properties.signatureAlgorithm();
    }

    /** @return el CMS en DER, codificado en Base64, tal como lo espera loginCms */
    public String firmar(byte[] certificadoPem, byte[] clavePrivadaPem, String xml) {
        ParCertificado par = credentialReader.leer(certificadoPem, clavePrivadaPem);
        try {
            ContentSigner firmante = new JcaContentSignerBuilder(algoritmoFirma)
                    .setProvider(PemCredentialReader.BOUNCY_CASTLE)
                    .build(par.clavePrivada());

            CMSSignedDataGenerator generador = new CMSSignedDataGenerator();
            generador.addSignerInfoGenerator(new JcaSignerInfoGeneratorBuilder(
                    new JcaDigestCalculatorProviderBuilder()
                            .setProvider(PemCredentialReader.BOUNCY_CASTLE)
                            .build())
                    .build(firmante, par.certificado()));
            generador.addCertificates(new JcaCertStore(List.of(par.certificado())));

            CMSSignedData firmado = generador.generate(
                    new CMSProcessableByteArray(xml.getBytes(StandardCharsets.UTF_8)), true);
            return Base64.getEncoder().encodeToString(firmado.getEncoded("DER"));
        } catch (OperatorCreationException | CertificateEncodingException | CMSException | IOException e) {
            throw new AutenticacionAutoridadException(CREDENCIAL_INVALIDA, "No se pudo firmar el pedido de acceso", e);
        }
    }
}
