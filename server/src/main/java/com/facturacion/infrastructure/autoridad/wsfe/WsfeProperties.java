package com.facturacion.infrastructure.autoridad.wsfe;

import com.facturacion.domain.certificado.Ambiente;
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

    public record Endpoints(@NotNull URI homologacion, @NotNull URI produccion) {
    }

    public URI endpoint(Ambiente ambiente) {
        return switch (ambiente) {
            case TEST -> endpoints.homologacion();
            case LIVE -> endpoints.produccion();
        };
    }
}
