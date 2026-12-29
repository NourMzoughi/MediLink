package com.medilink.forum.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Étape 7 : Swagger UI -> http://localhost:8084/swagger-ui.html */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI forumOpenApi() {
        return new OpenAPI().info(new Info()
                .title("MediLink - Forum & Communauté API")
                .version("1.0.0")
                .description("Espace d'entraide : catégories, publications, commentaires, "
                        + "signalements, recherche et modération.")
                .contact(new Contact().name("MediLink - Étudiant 4")));
    }
}
