package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ManageCredentialsUseCase {

    /**
     * Validates the certificate and key pair, checks that the certificate belongs to the given CUIT and
     * stores it encrypted. If there was an active one for that CUIT and environment, it is replaced.
     *
     * @throws InvalidDataException if the CUIT, certificate or key are not valid
     */
    CredentialSummary register(DashboardSession session, RegisterCredentialCommand command);

    List<CredentialSummary> list(DashboardSession session);

    /** @param cuit as typed by the user; dashes are accepted */
    record RegisterCredentialCommand(Environment environment, String cuit, byte[] certificatePem, byte[] privateKeyPem) {

        @Override
        public String toString() {
            return "RegisterCredentialCommand[environment=" + environment + ", cuit=" + cuit + "]";
        }
    }

    /** @param status ACTIVE, REPLACED or REVOKED */
    /**
     * @param delegated connected by delegation: no certificate of its own, so it never expires
     * @param validFrom null when delegated
     * @param validUntil null when delegated
     */
    record CredentialSummary(UUID id, Environment environment, long cuit, Instant validFrom, Instant validUntil,
            String status, Instant createdAt, boolean delegated) {
    }
}
