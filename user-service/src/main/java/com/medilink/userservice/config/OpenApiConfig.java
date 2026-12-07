package com.medilink.userservice.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI userServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("MediLink - User Service API")
                        .description("Microservice de gestion des utilisateurs et des profils (Patients, Médecins, Bénévoles) de la plateforme MediLink.")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("Équipe MediLink - ESPRIT AWD")));
    }
}
