package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.certificate.DecryptedCredential;
import java.util.Optional;
import java.util.UUID;

public interface CredentialPort {

    /** The tenant's active credential for the environment, with the material already decrypted. */
    DecryptedCredential getActive(UUID tenantId, Environment environment);

    /**
     * The CUIT companies authorize in ARCA to connect by delegation: the platform's own. Empty when
     * delegation is not available in that environment.
     */
    default Optional<Long> delegateCuit(Environment environment) {
        return Optional.empty();
    }

    /** Whether the tenant is the platform itself, whose certificate signs for delegated companies. */
    default boolean isPlatform(UUID tenantId) {
        return false;
    }

    /**
     * The platform company's own credential in that environment, used for queries the platform makes on
     * its own behalf (for example the taxpayer registry). Empty if not configured.
     */
    default Optional<DecryptedCredential> platformCredential(Environment environment) {
        return Optional.empty();
    }

    /** The CUIT of one of the tenant's credentials, active or not: the issuer of the vouchers made with it. */
    default long cuitOf(UUID tenantId, UUID credentialId) {
        throw new UnsupportedOperationException("cuitOf");
    }
}
