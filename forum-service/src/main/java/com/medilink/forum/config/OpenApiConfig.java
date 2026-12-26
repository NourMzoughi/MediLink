package com.medilink.forum.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Étape 7 : Swagger UI -> http://localhost:8084/swagger-ui.html */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI forumOpenApi() {
        // Étape 11 : bouton « Authorize » de Swagger -> coller un jeton Keycloak (sans le mot Bearer)
        return new OpenAPI()
                .components(new Components().addSecuritySchemes("keycloak", new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                        .description("Jeton d'accès Keycloak (realm medilink)")))
                .addSecurityItem(new SecurityRequirement().addList("keycloak"))
                .info(new Info()
                .title("MediLink - Forum & Communauté API")
                .version("1.0.0")
                .description("Espace d'entraide : catégories, publications, commentaires, "
                        + "signalements, recherche et modération.")
                .contact(new Contact().name("MediLink - Étudiant 4")));
    }
}
