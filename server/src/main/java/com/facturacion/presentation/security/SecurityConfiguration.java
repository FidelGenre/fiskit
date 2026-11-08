package com.facturacion.presentation.security;

import com.facturacion.application.port.in.AdministrarPlataformaUseCase;
import com.facturacion.application.port.in.AutenticarApiKeyUseCase;
import com.facturacion.application.port.in.AutenticarPanelUseCase;
import com.facturacion.application.port.in.LimitarUsoUseCase;
import com.facturacion.presentation.rest.error.ApiErrors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

/**
 * Dos superficies sin estado (sin sesiones, cookies ni CSRF):
 * <ul>
 *   <li>/internal/**: solo el servidor del dashboard, con token interno y sesión de usuario.
 *   <li>/v1/**: la API pública, con API key.
 * </ul>
 * Los filtros no son beans: si lo fueran, Spring Boot también los registraría como filtros de servlet.
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

    @Bean
    @Order(1)
    public SecurityFilterChain interno(HttpSecurity http, AutenticarPanelUseCase autenticar,
            AdministrarPlataformaUseCase plataforma, ApiErrors errores) throws Exception {
        sinEstado(http.securityMatcher("/internal/**"))
                // Alta, login, logout y recuperación solo exigen el token interno; /internal/admin/**, una
                // sesión de admin; el resto, una sesión de empresa. El orden importa: gana la primera regla.
                // Auth routes only need the internal token; /internal/admin/** needs an admin session;
                // everything else needs a company session. First matching rule wins.
                .authorizeHttpRequests(reglas -> reglas
                        .requestMatchers("/internal/admin/auth/**").hasAuthority(ServidorPanelAuthentication.ROL_SERVIDOR)
                        .requestMatchers("/internal/admin/**").hasAuthority(AdminAuthentication.ROL_ADMIN)
                        .requestMatchers("/internal/auth/**").hasAuthority(ServidorPanelAuthentication.ROL_SERVIDOR)
                        .anyRequest().hasAuthority(PanelAuthentication.ROL_SESION))
                .exceptionHandling(manejo -> manejo
                        .authenticationEntryPoint((request, response, excepcion) -> errores.escribir(request, response,
                                HttpStatus.UNAUTHORIZED, ApiErrors.AUTHENTICATION, "internal_auth_invalid",
                                "Token interno inválido"))
                        .accessDeniedHandler((request, response, excepcion) -> errores.escribir(request, response,
                                HttpStatus.UNAUTHORIZED, ApiErrors.AUTHENTICATION, "session_invalid",
                                "La sesión no existe o venció. Iniciá sesión de nuevo.")))
                .addFilterBefore(new InternalTokenFilter(autenticar, plataforma), AnonymousAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain api(HttpSecurity http, AutenticarApiKeyUseCase autenticar, LimitarUsoUseCase limitar,
            ApiErrors errores)
            throws Exception {
        sinEstado(http)
                .authorizeHttpRequests(reglas -> reglas
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                        .permitAll()
                        .requestMatchers("/v1/**").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(manejo -> manejo
                        .authenticationEntryPoint((request, response, excepcion) -> {
                            boolean invalida = request.getAttribute(ApiKeyAuthenticationFilter.CLAVE_INVALIDA) != null;
                            errores.escribir(request, response, HttpStatus.UNAUTHORIZED, ApiErrors.AUTHENTICATION,
                                    invalida ? "api_key_invalid" : "api_key_missing",
                                    invalida
                                            ? "La API key no es válida, fue revocada o venció"
                                            : "Falta la API key. Enviala en el header Authorization: Bearer sk_...");
                        })
                        .accessDeniedHandler((request, response, excepcion) -> errores.escribir(request, response,
                                HttpStatus.FORBIDDEN, ApiErrors.AUTHENTICATION, "forbidden",
                                "La API key no tiene acceso a este recurso")))
                .addFilterBefore(new ApiKeyAuthenticationFilter(autenticar), AnonymousAuthenticationFilter.class);
        // Después de autenticar: el límite es por empresa / After authentication: the limit is per company
        http.addFilterAfter(new LimiteUsoFilter(limitar, errores), AnonymousAuthenticationFilter.class);
        return http.build();
    }

    private static HttpSecurity sinEstado(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
    }
}
