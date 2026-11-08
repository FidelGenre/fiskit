package com.invoicing.presentation.security;

import com.invoicing.application.port.in.PlatformAdminUseCase;
import com.invoicing.application.port.in.AuthenticateDashboardUseCase;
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
    public static final String HEADER_SESSION = "X-Session-Token";
    public static final String HEADER_ADMIN_SESSION = "X-Admin-Session-Token";

    private final AuthenticateDashboardUseCase authenticate;
    private final PlatformAdminUseCase platform;

    public InternalTokenFilter(AuthenticateDashboardUseCase authenticate, PlatformAdminUseCase platform) {
        this.authenticate = authenticate;
        this.platform = platform;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (authenticate.isInternalTokenValid(request.getHeader(HEADER_TOKEN))) {
            String admin = request.getHeader(HEADER_ADMIN_SESSION);
            Authentication authentication = admin != null
                    ? platform.session(admin).<Authentication>map(AdminAuthentication::new)
                            .orElseGet(DashboardServerAuthentication::new)
                    : authenticate.session(request.getHeader(HEADER_SESSION))
                            .<Authentication>map(DashboardAuthentication::new)
                            .orElseGet(DashboardServerAuthentication::new);
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }
        chain.doFilter(request, response);
    }
}
