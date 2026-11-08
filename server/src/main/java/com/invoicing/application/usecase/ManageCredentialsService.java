package com.invoicing.application.usecase;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ManageCredentialsUseCase;
import com.invoicing.application.port.out.CredentialRepository;
import com.invoicing.application.port.out.CertificateRequestRepository;
import com.invoicing.application.port.out.CertificateValidatorPort;
import com.invoicing.application.port.out.CertificateValidatorPort.CertificateInfo;
import com.invoicing.domain.invoice.Cuit;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class ManageCredentialsService implements ManageCredentialsUseCase {

    private static final int MAX_SIZE = 64 * 1024;

    private final CertificateValidatorPort validator;
    private final CredentialRepository credentials;
    private final CertificateRequestRepository requests;
    private final Clock clock;

    public ManageCredentialsService(CertificateValidatorPort validator, CredentialRepository credentials,
            CertificateRequestRepository requests, Clock clock) {
        this.validator = validator;
        this.credentials = credentials;
        this.requests = requests;
        this.clock = clock;
    }

    @Override
    public CredentialSummary register(DashboardSession session, RegisterCredentialCommand command) {
        if (command.environment() == null) {
            throw new InvalidDataException("environment", "El ambiente debe ser test o live");
        }
        long cuit = cuit(command.cuit());
        file("certificate", command.certificatePem());
        byte[] key = command.privateKeyPem();
        boolean pendingKey = key == null || key.length == 0;
        if (pendingKey) {
            Optional<byte[]> generated = requests.pendingKey(session.tenantId(), command.environment(), cuit, clock.instant());
            if (generated.isEmpty()) {
                throw new InvalidDataException("private_key",
                        "Subí la clave privada, o generá el pedido de certificado desde el asistente");
            }
            key = generated.get();
        } else {
            file("private_key", key);
        }

        CertificateInfo info = validate(command.certificatePem(), key, pendingKey);
        if (info.cuit() == null) {
            throw new InvalidDataException("certificate",
                    "El certificado no informa un CUIT (SERIALNUMBER). Usá el certificado que emite la autoridad fiscal.");
        }
        if (!Objects.equals(info.cuit(), cuit)) {
            throw new InvalidDataException("cuit",
                    "El CUIT no coincide con el del certificado (" + info.cuit() + ")");
        }
        CredentialSummary summary = credentials.register(session.tenantId(), command.environment(), cuit,
                command.certificatePem(), key, info);
        if (pendingKey) {
            requests.delete(session.tenantId(), command.environment(), cuit);
        }
        return summary;
    }

    /** Con la clave generada por nosotros, que no corresponda es un problema del certificado, no de la clave. */
    private CertificateInfo validate(byte[] certificate, byte[] key, boolean pendingKey) {
        try {
            return validator.validate(certificate, key);
        } catch (InvalidDataException e) {
            if (pendingKey && "private_key".equals(e.field())) {
                throw new InvalidDataException("certificate",
                        "El certificado no corresponde al último pedido generado para este CUIT. Subí el certificado que emitió la autoridad fiscal para ese pedido.");
            }
            throw e;
        }
    }

    @Override
    public List<CredentialSummary> list(DashboardSession session) {
        return credentials.list(session.tenantId());
    }

    static long cuit(String text) {
        String digits = text == null ? "" : text.replaceAll("[\\s-]", "");
        if (!digits.matches("\\d{11}") || !Cuit.isValid(Long.parseLong(digits))) {
            throw new InvalidDataException("cuit", "El CUIT no es válido");
        }
        return Long.parseLong(digits);
    }

    private static void file(String field, byte[] content) {
        if (content == null || content.length == 0) {
            throw new InvalidDataException(field, "Falta el archivo " + field);
        }
        if (content.length > MAX_SIZE) {
            throw new InvalidDataException(field, "El archivo " + field + " supera los 64 KB");
        }
    }
}
