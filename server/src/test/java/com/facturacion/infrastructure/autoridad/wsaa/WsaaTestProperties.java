package com.facturacion.infrastructure.autoridad.wsaa;

import java.net.URI;
import java.time.Duration;

final class WsaaTestProperties {

    private WsaaTestProperties() {
    }

    static WsaaProperties conAlgoritmo(String algoritmo) {
        return crear(URI.create("http://localhost:1/homo"), URI.create("http://localhost:1/prod"), algoritmo);
    }

    static WsaaProperties conEndpoints(URI homologacion, URI produccion) {
        return crear(homologacion, produccion, "SHA256withRSA");
    }

    private static WsaaProperties crear(URI homologacion, URI produccion, String algoritmo) {
        return new WsaaProperties(
                new WsaaProperties.Endpoints(homologacion, produccion),
                Duration.ofSeconds(2),
                Duration.ofSeconds(1),
                algoritmo,
                Duration.ofMinutes(10),
                Duration.ofMinutes(1),
                Duration.ofSeconds(60),
                Duration.ofMinutes(15),
                Duration.ofSeconds(30),
                Duration.ofMillis(50));
    }
}
