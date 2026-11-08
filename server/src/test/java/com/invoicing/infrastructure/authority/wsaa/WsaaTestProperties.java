package com.invoicing.infrastructure.authority.wsaa;

import java.net.URI;
import java.time.Duration;

final class WsaaTestProperties {

    private WsaaTestProperties() {
    }

    static WsaaProperties withAlgorithm(String algorithm) {
        return create(URI.create("http://localhost:1/homo"), URI.create("http://localhost:1/prod"), algorithm);
    }

    static WsaaProperties withEndpoints(URI testing, URI production) {
        return create(testing, production, "SHA256withRSA");
    }

    private static WsaaProperties create(URI testing, URI production, String algorithm) {
        return new WsaaProperties(
                new WsaaProperties.Endpoints(testing, production),
                Duration.ofSeconds(2),
                Duration.ofSeconds(1),
                algorithm,
                Duration.ofMinutes(10),
                Duration.ofMinutes(1),
                Duration.ofSeconds(60),
                Duration.ofMinutes(15),
                Duration.ofSeconds(30),
                Duration.ofMillis(50));
    }
}
