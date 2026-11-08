package com.facturacion.presentation.security;

import com.facturacion.application.command.SesionPanel;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Llamada del servidor del dashboard con una sesión válida. El principal es la sesión de la persona.
 *
 * <p>Dashboard server call with a valid session. The principal is the person's session.
 */
public class PanelAuthentication extends AbstractAuthenticationToken {

    public static final String ROL_SESION = "ROLE_SESION";

    private final SesionPanel sesion;

    public PanelAuthentication(SesionPanel sesion) {
        super(List.of(new SimpleGrantedAuthority(ServidorPanelAuthentication.ROL_SERVIDOR),
                new SimpleGrantedAuthority(ROL_SESION)));
        this.sesion = sesion;
        setAuthenticated(true);
    }

    @Override
    public SesionPanel getPrincipal() {
        return sesion;
    }

    @Override
    public Object getCredentials() {
        return null;
    }
}
