package tn.esprit.donsang.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Swagger UI -> http://localhost:8085/swagger-ui.html */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI bloodDonationOpenApi() {
        return new OpenAPI()
                // Bouton « Authorize » : coller le jeton Keycloak (Bearer)
                .components(new Components().addSecuritySchemes("keycloak",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("keycloak"))
                .info(new Info()
                .title("MediLink - Blood Donation & Health Campaigns API")
                .version("1.0.0")
                .description("Microservice de gestion des campagnes de santé, des dons de sang, "
                        + "de l'éligibilité des donneurs (56 jours) et des statistiques par groupe sanguin.")
                .contact(new Contact().name("MediLink - Amina (blood-donation-service)")));
    }
}
