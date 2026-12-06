package tn.esprit.pi5eme.learning.config;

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

    private static final String SECURITY_SCHEME_NAME = "BearerAuth";

    @Bean
    public OpenAPI tradingAcademyOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Trading Academy API - Salle de Marché & Apprentissage")
                        .description("API REST complète : Parcours ordonnés, déblocage séquentiel, quiz anti-triche, simulateur de marché temps réel, progression et recommandations adaptatives.")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("Équipe Trading Academy")
                                .email("contact@esprit.tn")))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME))
                .components(new Components()
                        .addSecuritySchemes(SECURITY_SCHEME_NAME, new SecurityScheme()
                                .name(SECURITY_SCHEME_NAME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Entrez le token JWT obtenu via POST /api/auth/login")));
    }
}

