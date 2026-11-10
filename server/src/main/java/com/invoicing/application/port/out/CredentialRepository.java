package com.invoicing.application.port.out;

import com.invoicing.application.port.in.ManageCredentialsUseCase.CredentialSummary;
import com.invoicing.application.port.out.CertificateValidatorPort.CertificateInfo;
import com.invoicing.domain.certificate.Environment;
import java.util.List;
import java.util.UUID;

/** Writes and lists credentials. The adapter encrypts the CUIT, certificate and key. */
public interface CredentialRepository {

    /** Stores the credential as ACTIVE and marks the previous one for the same CUIT and environment as REPLACED. */
    CredentialSummary register(UUID tenantId, Environment environment, long cuit, byte[] certificatePem,
            byte[] privateKeyPem, CertificateInfo info);

    /**
     * Stores a credential by delegation for the company's CUIT, without a certificate, as ACTIVE, and marks
     * the previous one for the same CUIT and environment as REPLACED.
     */
    CredentialSummary registerDelegated(UUID tenantId, Environment environment, long cuit);

    List<CredentialSummary> list(UUID tenantId);
}
