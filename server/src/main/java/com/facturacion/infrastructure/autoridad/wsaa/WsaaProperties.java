package com.facturacion.infrastructure.autoridad.wsaa;

import com.facturacion.domain.certificado.Ambiente;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.wsaa")
public record WsaaProperties(
        @NotNull @Valid Endpoints endpoints,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout,
        @NotBlank String signatureAlgorithm,
        @NotNull Duration traClockTolerance,
        @NotNull Duration renewalMargin,
        @NotNull Duration transientErrorBackoff,
        @NotNull Duration permanentErrorBackoff,
        @NotNull Duration renewalWait,
        @NotNull Duration renewalPollInterval) {

    public record Endpoints(@NotNull URI homologacion, @NotNull URI produccion) {
    }

    public URI endpoint(Ambiente ambiente) {
        return switch (ambiente) {
            case TEST -> endpoints.homologacion();
            case LIVE -> endpoints.produccion();
        };
    }
}
