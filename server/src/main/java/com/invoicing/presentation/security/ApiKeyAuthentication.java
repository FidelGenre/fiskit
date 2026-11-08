package com.invoicing.presentation.security;

import com.invoicing.application.command.TenantContext;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;

/** Petición autenticada con una API key. El principal es el contexto del tenant. */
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

    /** Nunca se conserva la clave en memoria más allá del filtro. */
    @Override
    public Object getCredentials() {
        return null;
    }
}
