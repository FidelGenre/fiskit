package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.out.AuthorityInvoicingPort.AuthorityPointOfSale;
import com.invoicing.application.port.out.CertificateRequestRepository.PendingRequest;
import com.invoicing.domain.certificate.Environment;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Asistente para conectar una empresa con la autoridad fiscal desde el dashboard. */
public interface ConnectAuthorityUseCase {

    /**
     * Genera una clave privada, la guarda cifrada y devuelve el pedido de certificado (CSR) para subir a la
     * autoridad fiscal. Después alcanza con subir el certificado, sin la clave.
     *
     * @throws DatosInvalidosException si el CUIT, la razón social o el alias no son válidos
     */
    CertificateRequest generateRequest(DashboardSession session, GenerateRequestCommand command);

    /** Pide un ticket de acceso con el certificado activo y consulta los puntos de venta. Nunca lanza por errores de la autoridad fiscal. */
    ConnectionResult testConnection(DashboardSession session, Environment environment);

    Settings settings(DashboardSession session);

    /**
     * @param puntoVenta null lo borra
     * @throws DatosInvalidosException si no está entre 1 y 99999
     */
    void saveDefaultPointOfSale(DashboardSession session, Environment environment, Integer pointOfSale);

    /** Para la API: el punto de venta a usar cuando la petición no lo informa. */
    Optional<Integer> defaultPointOfSale(UUID tenantId, Environment environment);

    /** @param cuit tal como lo escribió el usuario; se aceptan guiones */
    record GenerateRequestCommand(Environment environment, String cuit, String companyName, String alias) {
    }

    record CertificateRequest(String csrPem, String fileName) {
    }

    enum StepStatus { OK, ERROR, SKIPPED }

    /**
     * @param clave certificate, authentication o invoicing
     * @param codigoAutoridad código de error de la autoridad fiscal, si lo informó
     */
    record ConnectionStep(String key, StepStatus status, String detail, String authorityCode) {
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
