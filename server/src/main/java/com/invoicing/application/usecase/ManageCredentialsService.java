package com.invoicing.application.usecase;

import com.invoicing.domain.message.Message;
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
            throw new InvalidDataException("environment", Message.of("environment.invalid"));
        }
        long cuit = cuit(command.cuit());
        file("certificate", command.certificatePem());
        byte[] key = command.privateKeyPem();
        boolean pendingKey = key == null || key.length == 0;
        if (pendingKey) {
            Optional<byte[]> generated = requests.pendingKey(session.tenantId(), command.environment(), cuit, clock.instant());
            if (generated.isEmpty()) {
                throw new InvalidDataException("private_key",
                        Message.of("credentials.privateKey.missing"));
            }
            key = generated.get();
        } else {
            file("private_key", key);
        }

        CertificateInfo info = validate(command.certificatePem(), key, pendingKey);
        if (info.cuit() == null) {
            throw new InvalidDataException("certificate",
                    Message.of("credentials.certificate.noCuit"));
        }
        if (!Objects.equals(info.cuit(), cuit)) {
            throw new InvalidDataException("cuit",
                    Message.of("credentials.cuit.mismatch", info.cuit()));
        }
        CredentialSummary summary = credentials.register(session.tenantId(), command.environment(), cuit,
                command.certificatePem(), key, info);
        if (pendingKey) {
            requests.delete(session.tenantId(), command.environment(), cuit);
        }
        return summary;
    }

    /** With the key we generated, a mismatch is a certificate problem, not a key problem. */
    private CertificateInfo validate(byte[] certificate, byte[] key, boolean pendingKey) {
        try {
            return validator.validate(certificate, key);
        } catch (InvalidDataException e) {
            if (pendingKey && "private_key".equals(e.field())) {
                throw new InvalidDataException("certificate",
                        Message.of("credentials.certificate.notPending"));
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
            throw new InvalidDataException("cuit", Message.of("cuit.invalid"));
        }
        return Long.parseLong(digits);
    }

    private static void file(String field, byte[] content) {
        if (content == null || content.length == 0) {
            throw new InvalidDataException(field, Message.of("file.missing", field));
        }
        if (content.length > MAX_SIZE) {
            throw new InvalidDataException(field, Message.of("file.tooLarge", field));
        }
    }
}
