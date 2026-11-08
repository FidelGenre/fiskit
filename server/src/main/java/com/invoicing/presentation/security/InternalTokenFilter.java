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
 * Authenticates /internal/**, which only the dashboard server calls (backend-for-frontend pattern):
 * <ol>
 *   <li>The internal token, which never reaches the browser, proves the caller is our server.
 *   <li>The session token, which the dashboard server keeps in an httpOnly cookie, identifies the person
 *       and, through them, the company. The tenant is never taken from a header.
 *   <li>For the /admin panel, an admin session token arrives instead of the session token.
 * </ol>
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
