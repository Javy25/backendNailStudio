package com.nailstudio.backend;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Configura la documentación OpenAPI de las rutas versionadas del backend. */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI nailStudioOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("NailStudio API")
                        .version("v1")
                        .description("API REST para servicios, categorías, promociones, reservas y pagos de NailStudio. "
                                + "Las operaciones privadas aceptan tokens propios como Bearer JWT."))
                .components(new Components().addSecuritySchemes("BearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }

    @Bean
    public GroupedOpenApi apiV1() {
        return GroupedOpenApi.builder()
                .group("v1")
                .pathsToMatch("/api/v1/**")
                .build();
    }
}
