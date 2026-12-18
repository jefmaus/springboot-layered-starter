package com.example.app.orders.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.BDDMockito.given;

import com.example.app.orders.config.OrderProperties;
import com.example.app.orders.service.OrderService;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.security.core.context.SecurityContextHolder;

/** El job no tiene reglas: se registra con el intervalo configurado y llama al service como la aplicación. */
@ExtendWith(MockitoExtension.class)
class OrderExpirationJobTest {

    private static final Duration INTERVAL = Duration.ofMinutes(15);

    @Mock
    private OrderService orderService;

    private OrderExpirationJob job() {
        return new OrderExpirationJob(
                orderService, new OrderProperties(new OrderProperties.Expiration(Duration.ofHours(48), INTERVAL, 100)));
    }

    @Test
    @DisplayName("Se registra como tarea de intervalo fijo, con el intervalo de las propiedades")
    void registersFixedDelayTask() {
        ScheduledTaskRegistrar registrar = new ScheduledTaskRegistrar();

        job().configureTasks(registrar);

        assertThat(registrar.getFixedDelayTaskList()).singleElement().satisfies(task -> {
            assertThat(task.getIntervalDuration()).isEqualTo(INTERVAL);
            assertThat(task.getInitialDelayDuration()).isEqualTo(INTERVAL);
        });
    }

    @Test
    @DisplayName("Llama al service como system; un error se registra y no mata al planificador")
    void runsAsSystemAndSurvivesErrors() {
        AtomicReference<String> caller = new AtomicReference<>();
        given(orderService.expirePendingOrders())
                .willAnswer(call -> {
                    caller.set(SecurityContextHolder.getContext()
                            .getAuthentication()
                            .getName());
                    return 3;
                })
                .willThrow(new IllegalStateException("base caída"));

        job().expirePendingOrders();
        assertThat(caller).hasValue("system");

        assertThatCode(job()::expirePendingOrders).doesNotThrowAnyException();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
