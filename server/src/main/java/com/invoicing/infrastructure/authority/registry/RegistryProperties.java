package com.invoicing.infrastructure.authority.registry;

import com.invoicing.domain.certificate.Environment;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.registry")
public record RegistryProperties(
        @NotNull @Valid Endpoints endpoints,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout) {

    public record Endpoints(@NotNull URI testing, @NotNull URI production) {
    }

    public URI endpoint(Environment environment) {
        return switch (environment) {
            case TEST -> endpoints.testing();
            case LIVE -> endpoints.production();
        };
    }
}
