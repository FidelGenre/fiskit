package com.facturacion.presentation.security;

import com.facturacion.application.port.in.LimitarUsoUseCase;
import com.facturacion.application.port.in.LimitarUsoUseCase.Consumo;
import com.facturacion.presentation.rest.error.ApiErrors;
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
public class LimiteUsoFilter extends OncePerRequestFilter {

    public static final String HEADER_LIMITE = "X-RateLimit-Limit";
    public static final String HEADER_RESTANTE = "X-RateLimit-Remaining";
    public static final String HEADER_REINICIO = "X-RateLimit-Reset";

    private final LimitarUsoUseCase limitar;
    private final ApiErrors errores;

    public LimiteUsoFilter(LimitarUsoUseCase limitar, ApiErrors errores) {
        this.limitar = limitar;
        this.errores = errores;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof ApiKeyAuthentication autenticacion)) {
            chain.doFilter(request, response);
            return;
        }
        Consumo consumo = limitar.api(autenticacion.getPrincipal());
        long segundos = Math.max(1, (consumo.reinicio().toMillis() + 999) / 1000);
        response.setHeader(HEADER_LIMITE, Integer.toString(consumo.limite()));
        response.setHeader(HEADER_RESTANTE, Integer.toString(consumo.restante()));
        response.setHeader(HEADER_REINICIO, Long.toString(segundos));
        if (!consumo.permitido()) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(segundos));
            errores.escribir(request, response, HttpStatus.TOO_MANY_REQUESTS, ApiErrors.RATE_LIMIT, "rate_limited",
                    "Superaste el límite de " + consumo.limite() + " pedidos. Reintentá en " + segundos + " segundos.");
            return;
        }
        chain.doFilter(request, response);
    }
}
