package com.invoicing.presentation.security;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Llamada del servidor del dashboard sin sesión: solo puede usar /internal/auth/** (alta, login y
 * logout).
 *
 * <p>Dashboard server call without a session: it can only use /internal/auth/** (sign-up, login and
 * logout).
 */
public class DashboardServerAuthentication extends AbstractAuthenticationToken {

    public static final String ROLE_SERVER = "ROLE_SERVIDOR_PANEL";

    public DashboardServerAuthentication() {
        super(List.of(new SimpleGrantedAuthority(ROLE_SERVER)));
        setAuthenticated(true);
    }

    @Override
    public Object getPrincipal() {
        return "dashboard-server";
    }

    @Override
    public Object getCredentials() {
        return null;
    }
}
