package com.facturacion.presentation.security;

import com.facturacion.application.port.in.AdministrarPlataformaUseCase;
import com.facturacion.application.port.in.AutenticarPanelUseCase;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Autentica /internal/**, que solo llama el servidor del dashboard (patrón backend-for-frontend):
 * <ol>
 *   <li>El token interno, que nunca llega al navegador, prueba que llama nuestro servidor.
 *   <li>El token de sesión, que el servidor del dashboard guarda en una cookie httpOnly, identifica a
 *       la persona y, con ella, a la empresa. El tenant nunca se toma de un header.
 *   <li>Para el panel /admin, en lugar del token de sesión llega el de una sesión de admin.
 * </ol>
 *
 * <p>Authenticates /internal/**, called only by the dashboard server: the internal token proves the
 * caller is our server; the session token identifies the person and, through them, the company. The
 * tenant is never taken from a header.
 */
public class InternalTokenFilter extends OncePerRequestFilter {

    public static final String HEADER_TOKEN = "X-Internal-Token";
    public static final String HEADER_SESION = "X-Session-Token";
    public static final String HEADER_SESION_ADMIN = "X-Admin-Session-Token";

    private final AutenticarPanelUseCase autenticar;
    private final AdministrarPlataformaUseCase plataforma;

    public InternalTokenFilter(AutenticarPanelUseCase autenticar, AdministrarPlataformaUseCase plataforma) {
        this.autenticar = autenticar;
        this.plataforma = plataforma;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (autenticar.tokenInternoValido(request.getHeader(HEADER_TOKEN))) {
            String admin = request.getHeader(HEADER_SESION_ADMIN);
            Authentication autenticacion = admin != null
                    ? plataforma.sesion(admin).<Authentication>map(AdminAuthentication::new)
                            .orElseGet(ServidorPanelAuthentication::new)
                    : autenticar.sesion(request.getHeader(HEADER_SESION))
                            .<Authentication>map(PanelAuthentication::new)
                            .orElseGet(ServidorPanelAuthentication::new);
            SecurityContextHolder.getContext().setAuthentication(autenticacion);
        }
        chain.doFilter(request, response);
    }
}
