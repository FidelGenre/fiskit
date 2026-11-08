package com.invoicing.presentation.security;

import com.invoicing.application.port.in.RateLimitUseCase;
import com.invoicing.application.port.in.RateLimitUseCase.Usage;
import com.invoicing.presentation.rest.error.ApiErrors;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Límite de uso de la API pública, por empresa y ambiente. Corre después de autenticar la API key;
 * los pedidos sin clave válida no cuentan (la entropía de las claves hace inútil adivinarlas).
 * Informa el estado en headers, como Stripe o GitHub.
 *
 * <p>Public API rate limit, per company and environment. Runs after API key authentication; requests
 * without a valid key are not counted. Reports the state in headers.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    public static final String HEADER_LIMIT = "X-RateLimit-Limit";
    public static final String HEADER_REMAINING = "X-RateLimit-Remaining";
    public static final String HEADER_RESET = "X-RateLimit-Reset";

    private final RateLimitUseCase limit;
    private final ApiErrors errors;

    public RateLimitFilter(RateLimitUseCase limit, ApiErrors errors) {
        this.limit = limit;
        this.errors = errors;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof ApiKeyAuthentication authentication)) {
            chain.doFilter(request, response);
            return;
        }
        Usage usage = limit.api(authentication.getPrincipal());
        long seconds = Math.max(1, (usage.restart().toMillis() + 999) / 1000);
        response.setHeader(HEADER_LIMIT, Integer.toString(usage.limit()));
        response.setHeader(HEADER_REMAINING, Integer.toString(usage.remaining()));
        response.setHeader(HEADER_RESET, Long.toString(seconds));
        if (!usage.allowed()) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
            errors.write(request, response, HttpStatus.TOO_MANY_REQUESTS, ApiErrors.RATE_LIMIT, "rate_limited",
                    "Superaste el límite de " + usage.limit() + " pedidos. Reintentá en " + seconds + " segundos.");
            return;
        }
        chain.doFilter(request, response);
    }
}
