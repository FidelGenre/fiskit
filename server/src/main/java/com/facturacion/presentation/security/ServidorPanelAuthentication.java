package com.facturacion.presentation.security;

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
public class ServidorPanelAuthentication extends AbstractAuthenticationToken {

    public static final String ROL_SERVIDOR = "ROLE_SERVIDOR_PANEL";

    public ServidorPanelAuthentication() {
        super(List.of(new SimpleGrantedAuthority(ROL_SERVIDOR)));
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
