package com.invoicing.presentation.security;

import com.invoicing.domain.message.Message;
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
 * Two stateless surfaces (no sessions, cookies or CSRF):
 * <ul>
 *   <li>/internal/**: only the dashboard server, with internal token and user session.
 *   <li>/v1/**: the public API, with an API key.
 * </ul>
 * The filters are not beans: if they were, Spring Boot would also register them as servlet filters.
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

    @Bean
    @Order(1)
    public SecurityFilterChain internal(HttpSecurity http, AuthenticateDashboardUseCase authenticate,
            PlatformAdminUseCase platform, ApiErrors errors) throws Exception {
        stateless(http.securityMatcher("/internal/**"))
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
                                Message.of("auth.internalToken.invalid")))
                        .accessDeniedHandler((request, response, exception) -> errors.write(request, response,
                                HttpStatus.UNAUTHORIZED, ApiErrors.AUTHENTICATION, "session_invalid",
                                Message.of("auth.session.invalid"))))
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
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
                                "/webhooks/mercadopago", "/webhooks/mercadopago/sellers", "/webhooks/tiendanube",
                                "/webhooks/tiendanube/*")
                        .permitAll()
                        .requestMatchers("/v1/**").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, exception) -> {
                            boolean invalid = request.getAttribute(ApiKeyAuthenticationFilter.INVALID_KEY) != null;
                            errors.write(request, response, HttpStatus.UNAUTHORIZED, ApiErrors.AUTHENTICATION,
                                    invalid ? "api_key_invalid" : "api_key_missing",
                                    invalid
                                            ? Message.of("auth.apiKey.invalid")
                                            : Message.of("auth.apiKey.missing"));
                        })
                        .accessDeniedHandler((request, response, exception) -> errors.write(request, response,
                                HttpStatus.FORBIDDEN, ApiErrors.AUTHENTICATION, "forbidden",
                                Message.of("auth.forbidden"))))
                .addFilterBefore(new ApiKeyAuthenticationFilter(authenticate), AnonymousAuthenticationFilter.class);
        // After authentication: the limit is per company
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
