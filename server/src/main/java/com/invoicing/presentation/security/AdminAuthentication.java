package com.invoicing.presentation.security;

import com.invoicing.application.command.AdminSession;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Llamada del servidor del dashboard con una sesión de admin de la plataforma. No tiene el rol de
 * sesión de empresa: un admin no puede usar las rutas de una empresa (ni al revés).
 *
 * <p>Dashboard server call with a platform admin session. It lacks the company session role, so an
 * admin cannot use company routes (nor the other way around).
 */
public class AdminAuthentication extends AbstractAuthenticationToken {

    public static final String ROLE_ADMIN = "ROLE_ADMIN_PLATAFORMA";

    private final AdminSession session;

    public AdminAuthentication(AdminSession session) {
        super(List.of(new SimpleGrantedAuthority(DashboardServerAuthentication.ROLE_SERVER),
                new SimpleGrantedAuthority(ROLE_ADMIN)));
        this.session = session;
        setAuthenticated(true);
    }

    @Override
    public AdminSession getPrincipal() {
        return session;
    }

    @Override
    public Object getCredentials() {
        return null;
    }
}
