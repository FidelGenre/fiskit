package com.facturacion.presentation.security;

import com.facturacion.application.command.ContextoTenant;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;

/** Petición autenticada con una API key. El principal es el contexto del tenant. */
public class ApiKeyAuthentication extends AbstractAuthenticationToken {

    private final ContextoTenant contexto;

    public ApiKeyAuthentication(ContextoTenant contexto) {
        super(List.of());
        this.contexto = contexto;
        setAuthenticated(true);
    }

    @Override
    public ContextoTenant getPrincipal() {
        return contexto;
    }

    /** Nunca se conserva la clave en memoria más allá del filtro. */
    @Override
    public Object getCredentials() {
        return null;
    }
}
