package com.invoicing.application.port.in;

import com.invoicing.domain.message.Message;
import com.invoicing.application.command.DashboardSession;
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

    record Settings(Map<Environment, Integer> defaultPointsOfSale, List<PendingRequest> pendingRequests) {

        public Settings {
            defaultPointsOfSale = Map.copyOf(defaultPointsOfSale);
            pendingRequests = List.copyOf(pendingRequests);
        }
    }
}
