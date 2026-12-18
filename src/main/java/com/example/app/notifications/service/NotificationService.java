package com.example.app.notifications.service;

import com.example.app.notifications.client.EmailClient;
import com.example.app.notifications.mapper.EmailMapper;
import com.example.app.orders.api.OrderCancelled;
import com.example.app.orders.api.OrderConfirmed;
import com.example.app.users.api.UserDirectory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * Capa: service. Avisa a los clientes por email de lo que pasa con sus órdenes.
 *
 * No conoce orders ni users por dentro: recibe los eventos de orders.api,
 * pregunta el email a users.api.UserDirectory y lo envía con EmailClient, sin saber si
 * detrás hay un proveedor HTTP o solo el log.
 *
 * Solo la aplicación (ADMIN): la llama OrderEventsListener como RunAs.system.
 * Ningún endpoint la expone.
 *
 * Sin @Transactional: el envío es una llamada HTTP, y tener una conexión de la base de
 * datos abierta mientras se espera al proveedor agotaría el pool. La consulta del email abre y
 * cierra su propia transacción corta.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final UserDirectory userDirectory;
    private final EmailClient emailClient;

    public NotificationService(UserDirectory userDirectory, EmailClient emailClient) {
        this.userDirectory = userDirectory;
        this.emailClient = emailClient;
    }

    /** Lanza EmailDeliveryException si el proveedor no lo acepta */
    @PreAuthorize("hasRole('ADMIN')")
    public void notifyOrderConfirmed(OrderConfirmed event) {
        userDirectory
                .findContact(event.customerId())
                .ifPresentOrElse(
                        contact -> emailClient.send(EmailMapper.orderConfirmed(contact, event)),
                        () -> log.info(
                                "La orden {} se confirmó; su cliente no tiene email y no se avisa", event.orderId()));
    }

    /** Lanza EmailDeliveryException si el proveedor no lo acepta */
    @PreAuthorize("hasRole('ADMIN')")
    public void notifyOrderCancelled(OrderCancelled event) {
        userDirectory
                .findContact(event.customerId())
                .ifPresentOrElse(
                        contact -> emailClient.send(EmailMapper.orderCancelled(contact, event)),
                        () -> log.info(
                                "La orden {} se canceló; su cliente no tiene email y no se avisa", event.orderId()));
    }
}
