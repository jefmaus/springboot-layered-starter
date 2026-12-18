package com.example.app.shared.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.example.app.shared.config.EventProperties;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

class FailedEventResubmissionJobTest {

    private final FailedEventPublications failedEvents = mock(FailedEventPublications.class);
    private final FailedEventResubmissionJob job = new FailedEventResubmissionJob(
            failedEvents,
            new EventProperties(
                    new EventProperties.Resubmission(Duration.ofMinutes(5), Duration.ofMinutes(1), 100, 10)));

    @Test
    @DisplayName("Se registra con el intervalo configurado")
    void registersTask() {
        ScheduledTaskRegistrar registrar = new ScheduledTaskRegistrar();

        job.configureTasks(registrar);

        assertThat(registrar.getFixedDelayTaskList())
                .singleElement()
                .satisfies(task -> assertThat(task.getIntervalDuration()).isEqualTo(Duration.ofMinutes(5)));
    }

    @Test
    @DisplayName("Reintenta los fallidos con edad mínima, lote y tope de intentos; un error no mata al planificador")
    void resubmitsWithOptions() {
        job.resubmitFailedEvents();

        ArgumentCaptor<ResubmissionOptions> options = ArgumentCaptor.forClass(ResubmissionOptions.class);
        verify(failedEvents).resubmit(options.capture());
        assertThat(options.getValue().getMinAge()).isEqualTo(Duration.ofMinutes(1));
        assertThat(options.getValue().getBatchSize()).isEqualTo(100);
        assertThat(options.getValue().getFilter().test(publicationWithAttempts(9)))
                .isTrue();
        assertThat(options.getValue().getFilter().test(publicationWithAttempts(10)))
                .as("con 10 intentos se deja de reintentar")
                .isFalse();

        willThrow(new IllegalStateException("base caída")).given(failedEvents).resubmit(any());
        assertThatCode(job::resubmitFailedEvents).doesNotThrowAnyException();
    }

    private static EventPublication publicationWithAttempts(int attempts) {
        EventPublication publication = mock(EventPublication.class);
        org.mockito.BDDMockito.given(publication.getCompletionAttempts()).willReturn(attempts);
        return publication;
    }
}
