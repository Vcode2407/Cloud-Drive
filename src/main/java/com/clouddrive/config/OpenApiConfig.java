package com.clouddrive.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI cloudDriveOpenApi() {
        String bearer = "bearer-jwt";
        return new OpenAPI()
                .info(new Info()
                        .title("CloudDrive API")
                        .description("Scalable cloud storage backend with JWT auth, S3, Redis, PostgreSQL, and Elasticsearch")
                        .version("v1")
                        .contact(new Contact().name("CloudDrive Platform Team")))
                .components(new Components().addSecuritySchemes(bearer,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(bearer));
    }
}
