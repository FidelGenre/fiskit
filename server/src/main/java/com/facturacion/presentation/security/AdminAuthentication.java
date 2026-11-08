package com.facturacion.presentation.security;

import com.facturacion.application.command.SesionAdmin;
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

    public static final String ROL_ADMIN = "ROLE_ADMIN_PLATAFORMA";

    private final SesionAdmin sesion;

    public AdminAuthentication(SesionAdmin sesion) {
        super(List.of(new SimpleGrantedAuthority(ServidorPanelAuthentication.ROL_SERVIDOR),
                new SimpleGrantedAuthority(ROL_ADMIN)));
        this.sesion = sesion;
        setAuthenticated(true);
    }

    @Override
    public SesionAdmin getPrincipal() {
        return sesion;
    }

    @Override
    public Object getCredentials() {
        return null;
    }
}
