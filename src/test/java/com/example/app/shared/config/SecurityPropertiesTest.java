package com.example.app.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * Sin la clave para firmar los tokens, la aplicación no arranca, y el mensaje dice qué variable de
 * entorno falta. Así un despliegue mal configurado falla al arrancar, no con la primera petición.
 */
class SecurityPropertiesTest {

    private static final String SECRET = "app.security.jwt.secret=0123456789-0123456789-0123456789";
    private static final String ISSUER = "app.security.jwt.issuer=mi-api";

    @Configuration
    @EnableConfigurationProperties({SecurityProperties.class, CorsConfig.CorsProperties.class})
    static class Config {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class);

    @Test
    @DisplayName("Con la clave y el emisor arranca; los tokens valen 12 horas y CORS no deja pasar a nadie por defecto")
    void bindsWithDefaults() {
        runner.withPropertyValues(SECRET, ISSUER).run(context -> {
            SecurityProperties properties = context.getBean(SecurityProperties.class);
            assertThat(properties.jwt().ttl()).isEqualTo(Duration.ofHours(12));
            assertThat(properties.jwt().issuer()).isEqualTo("mi-api");
            assertThat(properties.jwt().toString())
                    .as("la clave nunca sale en un log")
                    .doesNotContain("0123456789");
            assertThat(context.getBean(CorsConfig.CorsProperties.class).allowedOrigins())
                    .isEmpty();
        });
    }

    @Test
    @DisplayName("Sin APP_SECURITY_JWT_SECRET → no arranca y lo dice")
    void requiresSecret() {
        runner.withPropertyValues(ISSUER)
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("APP_SECURITY_JWT_SECRET"));
    }

    @Test
    @DisplayName("Una clave de menos de 32 caracteres o un token de más de 24 horas → no arranca")
    void rejectsWeakSecretAndLongTokens() {
        runner.withPropertyValues(ISSUER, "app.security.jwt.secret=corta")
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("al menos 32 caracteres"));
        runner.withPropertyValues(SECRET, ISSUER, "app.security.jwt.ttl=15d")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    @DisplayName("Un origen CORS con * → no arranca: los orígenes se escriben uno a uno")
    void rejectsWildcardOrigins() {
        runner.withPropertyValues(SECRET, ISSUER, "app.security.cors.allowed-origins=https://*.example.com")
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("debe ser un origen exacto, sin *"));
    }

    @Test
    @DisplayName("Los orígenes CORS exactos se leen como lista")
    void bindsOrigins() {
        runner.withPropertyValues(
                        SECRET,
                        ISSUER,
                        "app.security.cors.allowed-origins=https://app.example.com,http://localhost:5173")
                .run(context -> assertThat(
                                context.getBean(CorsConfig.CorsProperties.class).allowedOrigins())
                        .isEqualTo(List.of("https://app.example.com", "http://localhost:5173")));
    }
}
