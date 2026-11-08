package com.invoicing.application.port.out;

import com.invoicing.application.port.in.ManageCredentialsUseCase.CredentialSummary;
import com.invoicing.application.port.out.CertificateValidatorPort.CertificateInfo;
import com.invoicing.domain.certificate.Environment;
import java.util.List;
import java.util.UUID;

/** Escritura y listado de credentials. El adaptador cifra CUIT, certificado y clave. */
public interface CredentialRepository {

    /** Guarda la credencial como ACTIVE y deja REPLACED la anterior del mismo CUIT y ambiente. */
    CredentialSummary register(UUID tenantId, Environment environment, long cuit, byte[] certificatePem,
            byte[] privateKeyPem, CertificateInfo info);

    List<CredentialSummary> list(UUID tenantId);
}
