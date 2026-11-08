package com.invoicing.application.port.in;

import com.invoicing.application.command.TenantContext;
import java.util.Optional;

public interface AuthenticateApiKeyUseCase {

    /**
     * Resolves the tenant and environment of an API key. It does not say why a key is invalid, so it
     * gives no hints to someone guessing keys.
     *
     * @return empty if the key does not exist, is revoked or expired, or its tenant is not active
     */
    Optional<TenantContext> authenticate(String apiKey);
}
