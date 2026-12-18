package com.example.app.notifications.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Capa: config. Propiedades app.notifications.*.
 *
 * Sin configurar, no se envía ningún email (enabled: false, lo deja en el log). Para
 * enviarlos en producción:
 *   APP_NOTIFICATIONS_EMAIL_ENABLED=true
 *   APP_NOTIFICATIONS_EMAIL_BASE_URL=https://api.tu-proveedor.com
 *   APP_NOTIFICATIONS_EMAIL_FROM=no-reply@tu-dominio.com
 *
 * email: el envío de emails
 */
@Validated
@ConfigurationProperties("app.notifications")
public record NotificationProperties(@Valid @NotNull Email email) {

    /**
     * enabled: si se envían de verdad (client.http) o solo se registran (client.log)
     * baseUrl: la URL del API del proveedor; obligatoria si enabled
     * from: el remitente
     * fromName: el nombre que ve quien recibe el email
     * retry: los reintentos de un envío que falla por un error pasajero
     */
    public record Email(
            boolean enabled,
            URI baseUrl,
            @NotBlank @jakarta.validation.constraints.Email String from,
            String fromName,
            @Valid @NotNull Retry retry) {

        @AssertTrue(message = "base-url es obligatoria cuando enabled es true (APP_NOTIFICATIONS_EMAIL_BASE_URL)")
        boolean isBaseUrlPresentWhenEnabled() {
            return !enabled || baseUrl != null;
        }
    }

    /**
     * maxRetries: reintentos después del primer intento (0 = ninguno)
     * delay: espera antes del primer reintento; se duplica en cada uno
     * maxDelay: la espera nunca pasa de aquí
     */
    public record Retry(
            @Min(0) @Max(10) int maxRetries,
            @NotNull Duration delay,
            @NotNull Duration maxDelay) {}
}
