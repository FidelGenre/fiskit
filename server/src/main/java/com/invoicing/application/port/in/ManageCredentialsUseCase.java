package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ManageCredentialsUseCase {

    /**
     * Valida el par certificado y clave, comprueba que el certificado sea del CUIT indicado y lo guarda
     * cifrado. Si ya había uno activo para ese CUIT y ambiente, queda reemplazado.
     *
     * @throws DatosInvalidosException si el CUIT, el certificado o la clave no son válidos
     */
    CredentialSummary register(DashboardSession session, RegisterCredentialCommand command);

    List<CredentialSummary> list(DashboardSession session);

    /** @param cuit tal como lo escribió el usuario; se aceptan guiones */
    record RegisterCredentialCommand(Environment environment, String cuit, byte[] certificatePem, byte[] privateKeyPem) {

        @Override
        public String toString() {
            return "RegistrarCredencialCommand[ambiente=" + environment + ", cuit=" + cuit + "]";
        }
    }

    /** @param estado ACTIVE, REPLACED o REVOKED */
    record CredentialSummary(
            UUID id, Environment environment, long cuit, Instant validFrom, Instant validUntil, String status, Instant createdAt) {
    }
}
