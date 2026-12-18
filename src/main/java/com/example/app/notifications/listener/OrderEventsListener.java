package com.example.app.notifications.listener;

import com.example.app.notifications.service.NotificationService;
import com.example.app.orders.api.OrderCancelled;
import com.example.app.orders.api.OrderConfirmed;
import com.example.app.shared.security.RunAs;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

/**
 * Capa: listener. Recibe los eventos de orders y se los pasa al service.
 *
 * Un listener es un punto de entrada, como un controller: sin reglas. @ApplicationModuleListener
 * (Spring Modulith) significa:
 *   - después del commit de quien publicó el evento: si la orden no se guardó, no hay aviso;
 *   - en otro hilo (@Async): confirmar la orden no espera al proveedor de email. Por
 *     eso no hay usuario en el contexto de seguridad y se llama al service con RunAs.system;
 *   - con registro: si este método lanza una excepción, el evento queda FAILED en
 *     event_publication y FailedEventResubmissionJob lo vuelve a entregar. Puede llegar
 *     más de una vez: un email repetido es aceptable; un cobro repetido no lo sería, y ese listener
 *     tendría que comprobar si ya lo hizo.
 *
 * propagation = NOT_SUPPORTED: por defecto abriría una transacción para todo el método, y
 * aquí solo hay una llamada HTTP. El nombre de la clase y de cada método forman el id del listener que
 * se guarda con el evento: renombrarlos deja huérfanos los eventos pendientes (ADR 0007).
 */
@Component
public class OrderEventsListener {

    private final NotificationService notificationService;

    public OrderEventsListener(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(OrderConfirmed event) {
        RunAs.system(() -> notificationService.notifyOrderConfirmed(event));
    }

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(OrderCancelled event) {
        RunAs.system(() -> notificationService.notifyOrderCancelled(event));
    }
}
