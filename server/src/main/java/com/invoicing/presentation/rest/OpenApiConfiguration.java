package com.invoicing.presentation.rest;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI contract published at /v3/api-docs and browsable at /swagger-ui.html. */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfiguration {

    /** @param productName visible product name; configured in app.product-name */
    @Bean
    public OpenAPI openApi(@Value("${app.product-name}") String productName) {
        return new OpenAPI()
                .info(new Info()
                        .title(productName)
                        .version("v1")
                        .description("Facturación electrónica con JSON. Autenticación: "
                                + "Authorization: Bearer sk_test_... (homologación) o sk_live_... (producción)."))
                .components(new Components().addSecuritySchemes("apiKey",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer")))
                .addSecurityItem(new SecurityRequirement().addList("apiKey"));
    }

    /**
     * springdoc builds the schemas with its own Jackson 2, which does not read the Jackson 3 @JsonNaming
     * annotations on the DTOs. Without this, the docs would show camelCase while the API responds in
     * snake_case. Every public and internal DTO uses snake_case.
     */
    @Bean
    public ModelResolver modelResolver() {
        return new ModelResolver(Json.mapper().copy().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE));
    }
}
