package com.invoicing.application.port.in;

import com.invoicing.domain.message.Message;
import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.ManageCredentialsUseCase.CredentialSummary;
import com.invoicing.application.port.out.AuthorityInvoicingPort.AuthorityPointOfSale;
import com.invoicing.application.port.out.CertificateRequestRepository.PendingRequest;
import com.invoicing.domain.certificate.Environment;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Wizard to connect a company with the tax authority from the dashboard. */
public interface ConnectAuthorityUseCase {

    /**
     * Generates a private key, stores it encrypted and returns the certificate signing request (CSR) to
     * upload to the tax authority. After that, uploading the certificate is enough, without the key.
     *
     * @throws InvalidDataException if the CUIT, company name or alias are not valid
     */
    CertificateRequest generateRequest(DashboardSession session, GenerateRequestCommand command);

    /**
     * Requests an access ticket with the active certificate and queries the points of sale. Never throws
     * because of tax authority errors.
     */
    ConnectionResult testConnection(DashboardSession session, Environment environment);

    /**
     * Connects the company without a certificate of its own: it authorized the platform's CUIT in ARCA, and
     * the platform invoices on its behalf. Replaces the active credential for that CUIT.
     *
     * @param cuit as typed by the user; dashes are accepted
     * @throws InvalidDataException if the CUIT is not valid, or delegation is not available in that environment
     */
    CredentialSummary connectByDelegation(DashboardSession session, Environment environment, String cuit);

    Settings settings(DashboardSession session);

    /**
     * @param pointOfSale null clears it
     * @throws InvalidDataException if it is not between 1 and 99999
     */
    void saveDefaultPointOfSale(DashboardSession session, Environment environment, Integer pointOfSale);

    /** For the API: the point of sale to use when the request does not include one. */
    Optional<Integer> defaultPointOfSale(UUID tenantId, Environment environment);

    /** @param cuit as typed by the user; dashes are accepted */
    record GenerateRequestCommand(Environment environment, String cuit, String companyName, String alias) {
    }

    record CertificateRequest(String csrPem, String fileName) {
    }

    enum StepStatus { OK, ERROR, SKIPPED }

    /**
     * @param key certificate, authentication or invoicing
     * @param authorityCode error code reported by the tax authority, if any
     */
    record ConnectionStep(String key, StepStatus status, Message detail, String authorityCode) {
    }

    record ConnectionResult(boolean successful, List<ConnectionStep> steps, List<AuthorityPointOfSale> pointsOfSale) {

        public ConnectionResult {
            steps = List.copyOf(steps);
            pointsOfSale = List.copyOf(pointsOfSale);
        }
    }

    /**
     * @param delegateCuit the CUIT to authorize in ARCA to connect without a certificate; null if not available
     * @param platform the company is the platform itself, which signs for the others and cannot authorize itself
     */
    record Settings(Map<Environment, Integer> defaultPointsOfSale, List<PendingRequest> pendingRequests,
            Long delegateCuit, boolean platform) {

        public Settings {
            defaultPointsOfSale = Map.copyOf(defaultPointsOfSale);
            pendingRequests = List.copyOf(pendingRequests);
        }
    }
}
