package tn.esprit.medilink.medicalrecord.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI medicalRecordOpenApi() {
        return new OpenAPI()
                .components(new Components().addSecuritySchemes("Keycloak", new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("Keycloak"))
                .info(new Info()
                .title("MediLink - Medical Record & Documents API")
                .description("MS5: medical records, history, documents and notes (fictitious data). "
                        + "Includes dynamic search/sort, PDF/Excel export, statistics and an AI assistant (Groq).")
                .version("1.0.0"));
    }
}
