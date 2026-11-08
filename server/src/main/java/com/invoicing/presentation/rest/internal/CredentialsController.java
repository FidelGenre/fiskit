package com.invoicing.presentation.rest.internal;

import com.invoicing.domain.message.Message;
import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ManageCredentialsUseCase;
import com.invoicing.application.port.in.ManageCredentialsUseCase.RegisterCredentialCommand;
import com.invoicing.presentation.rest.internal.InternalDtos.CredentialResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Uploads tax authority certificates from the dashboard. Never returns the certificate or the key.
 * Without private_key, the key from the last certificate request generated for that CUIT is used.
 */
@RestController
@RequestMapping(path = "/internal/credentials", produces = MediaType.APPLICATION_JSON_VALUE)
public class CredentialsController {

    private final ManageCredentialsUseCase credentials;

    public CredentialsController(ManageCredentialsUseCase credentials) {
        this.credentials = credentials;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public CredentialResponse upload(
            @AuthenticationPrincipal DashboardSession session,
            @RequestParam("environment") String environment,
            @RequestParam("cuit") String cuit,
            @RequestPart("certificate") MultipartFile certificate,
            @RequestPart(name = "private_key", required = false) MultipartFile privateKey) {
        RegisterCredentialCommand command = new RegisterCredentialCommand(
                InternalDtos.parseEnvironment(environment), cuit, read("certificate", certificate), privateKey == null ? null : read("private_key", privateKey));
        return CredentialResponse.from(credentials.register(session, command));
    }

    @GetMapping
    public List<CredentialResponse> list(@AuthenticationPrincipal DashboardSession session) {
        return credentials.list(session).stream().map(CredentialResponse::from).toList();
    }

    private static byte[] read(String field, MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new InvalidDataException(field, Message.of("file.unreadable", field));
        }
    }
}
