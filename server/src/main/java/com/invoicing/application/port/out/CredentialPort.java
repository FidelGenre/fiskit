package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.certificate.DecryptedCredential;
import java.util.UUID;

public interface CredentialPort {

    /** Credencial activa del tenant para el ambiente, con el material ya descifrado. */
    DecryptedCredential getActive(UUID tenantId, Environment environment);
}
