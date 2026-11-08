package com.invoicing.presentation.security;

import com.invoicing.application.port.in.PlatformAdminUseCase;
import com.invoicing.application.port.in.AuthenticateApiKeyUseCase;
import com.invoicing.application.port.in.AuthenticateDashboardUseCase;
import com.invoicing.application.port.in.RateLimitUseCase;
import com.invoicing.presentation.rest.error.ApiErrors;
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
    public SecurityFilterChain internal(HttpSecurity http, AuthenticateDashboardUseCase authenticate,
            PlatformAdminUseCase platform, ApiErrors errors) throws Exception {
        stateless(http.securityMatcher("/internal/**"))
                // Alta, login, logout y recuperación solo exigen el token interno; /internal/admin/**, una
                // sesión de admin; el resto, una sesión de empresa. El orden importa: gana la primera regla.
                // Auth routes only need the internal token; /internal/admin/** needs an admin session;
                // everything else needs a company session. First matching rule wins.
                .authorizeHttpRequests(rules -> rules
                        .requestMatchers("/internal/admin/auth/**").hasAuthority(DashboardServerAuthentication.ROLE_SERVER)
                        .requestMatchers("/internal/admin/**").hasAuthority(AdminAuthentication.ROLE_ADMIN)
                        .requestMatchers("/internal/auth/**").hasAuthority(DashboardServerAuthentication.ROLE_SERVER)
                        .anyRequest().hasAuthority(DashboardAuthentication.ROLE_SESSION))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, exception) -> errors.write(request, response,
                                HttpStatus.UNAUTHORIZED, ApiErrors.AUTHENTICATION, "internal_auth_invalid",
                                "Token interno inválido"))
                        .accessDeniedHandler((request, response, exception) -> errors.write(request, response,
                                HttpStatus.UNAUTHORIZED, ApiErrors.AUTHENTICATION, "session_invalid",
                                "La sesión no existe o venció. Iniciá sesión de nuevo.")))
                .addFilterBefore(new InternalTokenFilter(authenticate, platform), AnonymousAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain api(HttpSecurity http, AuthenticateApiKeyUseCase authenticate, RateLimitUseCase limit,
            ApiErrors errors)
            throws Exception {
        stateless(http)
                .authorizeHttpRequests(rules -> rules
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                        .permitAll()
                        .requestMatchers("/v1/**").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, exception) -> {
                            boolean invalid = request.getAttribute(ApiKeyAuthenticationFilter.INVALID_KEY) != null;
                            errors.write(request, response, HttpStatus.UNAUTHORIZED, ApiErrors.AUTHENTICATION,
                                    invalid ? "api_key_invalid" : "api_key_missing",
                                    invalid
                                            ? "La API key no es válida, fue revocada o venció"
                                            : "Falta la API key. Enviala en el header Authorization: Bearer sk_...");
                        })
                        .accessDeniedHandler((request, response, exception) -> errors.write(request, response,
                                HttpStatus.FORBIDDEN, ApiErrors.AUTHENTICATION, "forbidden",
                                "La API key no tiene acceso a este recurso")))
                .addFilterBefore(new ApiKeyAuthenticationFilter(authenticate), AnonymousAuthenticationFilter.class);
        // Después de autenticar: el límite es por empresa / After authentication: the limit is per company
        http.addFilterAfter(new RateLimitFilter(limit, errors), AnonymousAuthenticationFilter.class);
        return http.build();
    }

    private static HttpSecurity stateless(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
    }
}
