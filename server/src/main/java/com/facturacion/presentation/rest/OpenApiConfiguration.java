package com.facturacion.presentation.rest;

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

/** Contrato OpenAPI publicado en /v3/api-docs y navegable en /swagger-ui.html. */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfiguration {

    /** @param nombreProducto provisional hasta decidir la marca; se configura en app.product-name */
    @Bean
    public OpenAPI openApi(@Value("${app.product-name}") String nombreProducto) {
        return new OpenAPI()
                .info(new Info()
                        .title(nombreProducto)
                        .version("v1")
                        .description("Facturación electrónica con JSON. Autenticación: "
                                + "Authorization: Bearer sk_test_... (homologación) o sk_live_... (producción)."))
                .components(new Components().addSecuritySchemes("apiKey",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer")))
                .addSecurityItem(new SecurityRequirement().addList("apiKey"));
    }

    /**
     * springdoc genera los esquemas con su propio Jackson 2, que no lee las anotaciones @JsonNaming
     * de Jackson 3 de los DTO. Sin esto, la documentación mostraría camelCase mientras la API responde
     * en snake_case. Todos los DTO públicos e internos usan snake_case.
     */
    @Bean
    public ModelResolver modelResolver() {
        return new ModelResolver(Json.mapper().copy().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE));
    }
}
