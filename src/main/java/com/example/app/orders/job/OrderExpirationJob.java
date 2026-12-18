package com.example.app.orders.job;

import com.example.app.orders.config.OrderProperties;
import com.example.app.orders.service.OrderService;
import com.example.app.shared.security.RunAs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.stereotype.Component;

/**
 * Capa: job. Cancela cada app.orders.expiration.interval las órdenes que llevan PENDING más
 * de pending-ttl.
 *
 * Un job es un punto de entrada, como un controller, pero sin petición: no tiene reglas (las
 * aplica OrderService.expirePendingOrders()) y, como no hay token, llama al service como
 * la propia aplicación (RunAs.system).
 *
 * Con varias instancias, las dos pueden intentar caducar la misma orden: el bloqueo optimista deja
 * pasar solo a una y la otra la salta. Por eso no necesita un bloqueo distribuido (ADR 0007).
 */
@Component
@ConditionalOnBooleanProperty("app.orders.expiration.enabled")
public class OrderExpirationJob implements SchedulingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(OrderExpirationJob.class);

    private final OrderService orderService;
    private final OrderProperties.Expiration settings;

    public OrderExpirationJob(OrderService orderService, OrderProperties properties) {
        this.orderService = orderService;
        this.settings = properties.expiration();
    }

    /**
     * Se ejecuta una sola vez, al arrancar. Programa expirePendingOrders para que corra cada interval
     * (15 minutos por defecto).
     *
     * interval aparece dos veces: el primero es cada cuánto se repite la tarea y el segundo es
     * cuánto espera antes de la primera ejecución.
     */
    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        registrar.addFixedDelayTask(
                new FixedDelayTask(this::expirePendingOrders, settings.interval(), settings.interval()));
    }

    /** Una pasada. Un error no detiene la tarea: se registra y se vuelve a intentar en la siguiente. */
    public void expirePendingOrders() {
        try {
            // expirePendingOrders exige rol ADMIN y aquí no hay token: RunAs.system actúa como ADMIN.
            int expired = RunAs.system(orderService::expirePendingOrders);
            if (expired > 0) {
                log.info("{} órdenes PENDING caducaron y se cancelaron", expired);
            }
        } catch (RuntimeException e) {
            log.error("No se pudieron caducar las órdenes pendientes", e);
        }
    }
}
