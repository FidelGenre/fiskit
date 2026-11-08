package com.invoicing.presentation.security;

import com.invoicing.application.command.DashboardSession;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Llamada del servidor del dashboard con una sesión válida. El principal es la sesión de la persona.
 *
 * <p>Dashboard server call with a valid session. The principal is the person's session.
 */
public class DashboardAuthentication extends AbstractAuthenticationToken {

    public static final String ROLE_SESSION = "ROLE_SESION";

    private final DashboardSession session;

    public DashboardAuthentication(DashboardSession session) {
        super(List.of(new SimpleGrantedAuthority(DashboardServerAuthentication.ROLE_SERVER),
                new SimpleGrantedAuthority(ROLE_SESSION)));
        this.session = session;
        setAuthenticated(true);
    }

    @Override
    public DashboardSession getPrincipal() {
        return session;
    }

    @Override
    public Object getCredentials() {
        return null;
    }
}
