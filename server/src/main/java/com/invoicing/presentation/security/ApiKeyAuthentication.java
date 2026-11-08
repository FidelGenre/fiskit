package com.invoicing.presentation.security;

import com.invoicing.application.command.TenantContext;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;

/** Request authenticated with an API key. The principal is the tenant context. */
public class ApiKeyAuthentication extends AbstractAuthenticationToken {

    private final TenantContext context;

    public ApiKeyAuthentication(TenantContext context) {
        super(List.of());
        this.context = context;
        setAuthenticated(true);
    }

    @Override
    public TenantContext getPrincipal() {
        return context;
    }

    /** The key is never kept in memory beyond the filter. */
    @Override
    public Object getCredentials() {
        return null;
    }
}
