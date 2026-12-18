package com.example.app.shared.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.hibernate.validator.constraints.time.DurationMax;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Capa: config. Cómo emite y valida la aplicación sus tokens (app.security.*). El CORS
 * tiene sus propiedades en CorsConfig.
 *
 * jwt: la firma, el emisor y la duración de los tokens
 */
@Validated
@ConfigurationProperties("app.security")
public record SecurityProperties(@DefaultValue @Valid Jwt jwt) {

    /**
     * Los tokens los firma y los valida la propia aplicación, con HMAC-SHA256 y una clave secreta.
     *
     * secret: la clave. Sin valor por defecto en producción: llega por la variable de
     *   entorno APP_SECURITY_JWT_SECRET, y si falta la aplicación no arranca. Al menos 32
     *   caracteres aleatorios (256 bits), por ejemplo openssl rand -base64 48. Quien la
     *   tenga puede fabricar tokens de cualquier usuario: va en un gestor de secretos, nunca en el
     *   código ni en el repositorio. Cambiarla invalida todos los tokens emitidos.
     * issuer: el emisor (iss) que se escribe en cada token y se exige al validarlo.
     *   Por defecto, spring.application.name.
     * ttl: cuánto vale un token. Por defecto 12 horas; entre 1 minuto y 24 horas. Con tope,
     *   porque un token robado vale hasta que caduca.
     */
    public record Jwt(
            @NotBlank(
                    message = "falta la clave para firmar los tokens: define APP_SECURITY_JWT_SECRET"
                            + " (al menos 32 caracteres aleatorios, por ejemplo: openssl rand -base64 48)")
            @Size(min = 32, message = "debe tener al menos 32 caracteres (256 bits)")
            String secret,

            @NotBlank String issuer,

            @DefaultValue("12h") @NotNull @DurationMin(minutes = 1) @DurationMax(hours = 24)
            Duration ttl) {

        /** La clave para firmar (AuthConfig) y validar (SecurityConfig) los tokens, con HMAC-SHA256. */
        public SecretKey signingKey() {
            return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        }

        /** Sin la clave: un toString() puede acabar en un log o en un mensaje de error. */
        @Override
        public String toString() {
            return "Jwt[issuer=" + issuer + ", ttl=" + ttl + ", secret=***]";
        }
    }
}
