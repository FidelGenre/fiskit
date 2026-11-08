package com.invoicing.presentation.rest.internal;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.ManageApiKeysUseCase;
import com.invoicing.application.port.in.ManageApiKeysUseCase.CreatedApiKey;
import com.invoicing.application.port.in.ManageAccountUseCase;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.presentation.rest.internal.InternalDtos.ApiKeyResponse;
import com.invoicing.presentation.rest.internal.InternalDtos.CreateApiKeyRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/internal/api-keys", produces = MediaType.APPLICATION_JSON_VALUE)
public class ApiKeysController {

    private final ManageApiKeysUseCase apiKeys;
    private final ManageAccountUseCase accounts;

    public ApiKeysController(ManageApiKeysUseCase apiKeys, ManageAccountUseCase accounts) {
        this.apiKeys = apiKeys;
        this.accounts = accounts;
    }

    @GetMapping
    public List<ApiKeyResponse> list(@AuthenticationPrincipal DashboardSession session) {
        return apiKeys.list(session).stream().map(k -> ApiKeyResponse.from(k, null)).toList();
    }

    /**
     * La respuesta es la única vez que se ve el secreto completo. Las claves live exigen el email
     * verificado: emiten facturas con validez fiscal.
     */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiKeyResponse create(@AuthenticationPrincipal DashboardSession session, @RequestBody CreateApiKeyRequest payload) {
        Environment environment = InternalDtos.parseEnvironment(payload.environment());
        if (environment == Environment.LIVE) {
            accounts.requireEmailVerified(session);
        }
        CreatedApiKey created = apiKeys.create(session, environment, payload.name());
        return ApiKeyResponse.from(created.summary(), created.secret());
    }

    @PostMapping("/{id}/revoke")
    public ApiKeyResponse revoke(@AuthenticationPrincipal DashboardSession session, @PathVariable UUID id) {
        return ApiKeyResponse.from(apiKeys.revoke(session, id), null);
    }
}
