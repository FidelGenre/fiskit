package com.facturacion.presentation.security;

import com.facturacion.application.port.in.AutenticarApiKeyUseCase;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Lee "Authorization: Bearer sk_..." y, si la clave es válida, autentica la petición. Si no lo es,
 * deja la petición sin autenticar y la regla de autorización responde 401.
 */
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    static final String CLAVE_INVALIDA = ApiKeyAuthenticationFilter.class.getName() + ".invalida";
    private static final String PREFIJO = "Bearer ";

    private final AutenticarApiKeyUseCase autenticar;

    public ApiKeyAuthenticationFilter(AutenticarApiKeyUseCase autenticar) {
        this.autenticar = autenticar;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String encabezado = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (encabezado != null) {
            String clave = encabezado.regionMatches(true, 0, PREFIJO, 0, PREFIJO.length())
                    ? encabezado.substring(PREFIJO.length()).trim()
                    : null;
            autenticar.autenticar(clave).ifPresentOrElse(
                    contexto -> SecurityContextHolder.getContext().setAuthentication(new ApiKeyAuthentication(contexto)),
                    () -> request.setAttribute(CLAVE_INVALIDA, Boolean.TRUE));
        }
        chain.doFilter(request, response);
    }
}
