package com.example.app.shared.job;

import com.example.app.shared.config.EventProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.stereotype.Component;

/**
 * Capa: job (transversal). Vuelve a entregar los eventos cuyo listener falló.
 *
 * Cuando un listener lanza una excepción, Spring Modulith deja su publicación en
 * event_publication con estado FAILED: el evento no se pierde. Esta tarea los reentrega
 * cada app.events.resubmission.interval, solo los que fallaron hace al menos
 * min-age, y deja de insistir con los que ya lo intentaron max-attempts veces (se
 * quedan FAILED para revisarlos a mano: select * from event_publication where status = 'FAILED').
 *
 * Consecuencia: un listener puede ejecutarse más de una vez con el mismo evento (entrega "al
 * menos una vez"). Los listeners tienen que tolerarlo (ADR 0007).
 *
 * Se registra con SchedulingConfigurer y no con @Scheduled("${...}"): así el
 * intervalo sale de EventProperties, tipado y validado al arrancar.
 */
@Component
@ConditionalOnBooleanProperty("app.events.resubmission.enabled")
public class FailedEventResubmissionJob implements SchedulingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(FailedEventResubmissionJob.class);

    private final FailedEventPublications failedEvents;
    private final EventProperties.Resubmission settings;

    public FailedEventResubmissionJob(FailedEventPublications failedEvents, EventProperties properties) {
        this.failedEvents = failedEvents;
        this.settings = properties.resubmission();
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        registrar.addFixedDelayTask(
                new FixedDelayTask(this::resubmitFailedEvents, settings.interval(), settings.interval()));
    }

    /** Una pasada. Un error no detiene la tarea: se registra y se vuelve a intentar en la siguiente. */
    public void resubmitFailedEvents() {
        try {
            failedEvents.resubmit(ResubmissionOptions.defaults()
                    .withMinAge(settings.minAge())
                    .withBatchSize(settings.batchSize())
                    .withFilter(publication -> publication.getCompletionAttempts() < settings.maxAttempts()));
        } catch (RuntimeException e) {
            log.error("No se pudieron reintentar los eventos fallidos", e);
        }
    }
}
