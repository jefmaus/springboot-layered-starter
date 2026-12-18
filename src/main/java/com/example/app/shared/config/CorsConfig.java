package com.example.app.shared.config;

import jakarta.validation.constraints.Pattern;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Capa: config. CORS: qué webs (orígenes) pueden llamar al API desde el navegador. Todo lo del CORS
 * está en esta clase: las propiedades y las reglas.
 */
@Configuration
public class CorsConfig {

    /**
     * Las webs permitidas, de app.security.cors.allowed-origins en el YAML. Vacío (por defecto) =
     * ninguna. Cada una se escribe exacta (https://app.example.com), nunca con *.
     */
    @Validated
    @ConfigurationProperties("app.security.cors")
    public record CorsProperties(
            List<@Pattern(regexp = "https?://[^*\\s]+", message = "debe ser un origen exacto, sin *") String>
                    allowedOrigins) {

        public CorsProperties {
            allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
        }
    }

    /**
     * Sin cookies (allowCredentials = false): el token va en la cabecera Authorization.
     *
     * setMaxAge: segundos que el navegador guarda el permiso de CORS sin volver a preguntar
     * (OPTIONS). No tiene nada que ver con lo que dura el JWT.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        List<String> origins = properties.allowedOrigins();
        if (origins.isEmpty()) {
            return source;
        }
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins);
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setExposedHeaders(List.of("Location", "WWW-Authenticate"));
        cors.setAllowCredentials(false);
        cors.setMaxAge(3600L);
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }
}
