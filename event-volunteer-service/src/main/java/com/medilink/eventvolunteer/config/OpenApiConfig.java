package com.medilink.eventvolunteer.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    OpenAPI eventVolunteerApi() {
        return new OpenAPI().info(new Info()
                .title("MediLink - Event & Volunteer API")
                .version("1.0.0")
                .description("Gestion des événements de santé, inscriptions, missions et candidatures."));
    }
}
