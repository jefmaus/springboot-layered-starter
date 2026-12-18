package com.example.app.shared.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Capa: config. Propiedades app.events.*: qué hacer con los eventos cuyo listener falló.
 *
 * Spring Modulith guarda cada evento en event_publication y lo marca como FAILED si su
 * listener lanza una excepción (un proveedor de email caído, por ejemplo). FailedEventResubmissionJob
 * los vuelve a entregar cada interval. El interruptor app.events.resubmission.enabled
 * no está aquí: lo lee @ConditionalOnBooleanProperty en la tarea.
 *
 * resubmission: el reintento de los eventos fallidos
 */
@Validated
@ConfigurationProperties("app.events")
public record EventProperties(@Valid @NotNull Resubmission resubmission) {

    /**
     * interval: cada cuánto se buscan eventos fallidos
     * minAge: edad mínima de un fallo para reintentarlo: da tiempo a que el otro sistema se recupere
     * batchSize: cuántos eventos se reintentan en cada pasada
     * maxAttempts: a partir de cuántos intentos un evento se deja de reintentar (queda FAILED para revisarlo a mano)
     */
    public record Resubmission(
            @NotNull Duration interval,
            @NotNull Duration minAge,
            @Min(1) int batchSize,
            @Min(1) int maxAttempts) {}
}
