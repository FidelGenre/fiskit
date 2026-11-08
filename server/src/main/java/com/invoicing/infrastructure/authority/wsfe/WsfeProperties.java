package com.invoicing.infrastructure.authority.wsfe;

import com.invoicing.domain.certificate.Environment;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.wsfe")
public record WsfeProperties(
        @NotNull @Valid Endpoints endpoints,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout,
        @NotNull Duration numberingWait,
        @NotNull Duration numberingPollInterval) {

    public record Endpoints(@NotNull URI testing, @NotNull URI production) {
    }

    public URI endpoint(Environment environment) {
        return switch (environment) {
            case TEST -> endpoints.testing();
            case LIVE -> endpoints.production();
        };
    }
}
