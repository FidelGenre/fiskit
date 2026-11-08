package com.invoicing.presentation.security;

import com.invoicing.application.port.in.AuthenticateApiKeyUseCase;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Reads "Authorization: Bearer sk_..." and, if the key is valid, authenticates the request. If not, it
 * leaves the request unauthenticated and the authorization rule returns 401.
 */
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    static final String INVALID_KEY = ApiKeyAuthenticationFilter.class.getName() + ".invalida";
    private static final String PREFIX = "Bearer ";

    private final AuthenticateApiKeyUseCase authenticate;

    public ApiKeyAuthenticationFilter(AuthenticateApiKeyUseCase authenticate) {
        this.authenticate = authenticate;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null) {
            String key = header.regionMatches(true, 0, PREFIX, 0, PREFIX.length())
                    ? header.substring(PREFIX.length()).trim()
                    : null;
            authenticate.authenticate(key).ifPresentOrElse(
                    context -> SecurityContextHolder.getContext().setAuthentication(new ApiKeyAuthentication(context)),
                    () -> request.setAttribute(INVALID_KEY, Boolean.TRUE));
        }
        chain.doFilter(request, response);
    }
}
