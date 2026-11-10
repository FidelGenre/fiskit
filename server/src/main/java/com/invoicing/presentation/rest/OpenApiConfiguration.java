package com.invoicing.presentation.rest;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI contract published at /v3/api-docs and browsable at /swagger-ui.html. */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfiguration {

    /** @param productName visible product name; configured in app.product-name */
    @Bean
    public OpenAPI openApi(@Value("${app.product-name}") String productName,
            @Value("${app.public-api-url:https://api.fiskit.com.ar}") String apiUrl,
            @Value("${app.dashboard-url}") String dashboardUrl) {
        String site = dashboardUrl.endsWith("/") ? dashboardUrl.substring(0, dashboardUrl.length() - 1) : dashboardUrl;
        return new OpenAPI()
                .info(new Info()
                        .title(productName + " API")
                        .version("v1")
                        .description("""
                                Electronic invoicing with ARCA (Argentina) over REST and JSON: send the voucher,                                 get the CAE. Field names are snake_case; dates are YYYY-MM-DD and amounts have up                                 to 2 decimals.

                                **Authentication:** `Authorization: Bearer sk_test_...` issues against ARCA's                                 testing environment, without tax validity; `sk_live_...` issues real vouchers.                                 Create the keys in the dashboard.

                                **Errors** always share one format: `{"error": {"type", "code", "message", "param",                                 "request_id"}}`. Use `code` in your code; it is stable.

                                Step-by-step guide: %s/developers""".formatted(site)))
                .addServersItem(new Server().url(apiUrl).description("Production and testing (the API key "
                        + "chooses the environment)"))
                .components(new Components().addSecuritySchemes("apiKey",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer")
                                .description("Your API key: sk_test_... or sk_live_...")))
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
