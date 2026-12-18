package com.example.app.notifications.mapper;

import com.example.app.notifications.model.EmailMessage;
import com.example.app.orders.api.OrderCancelled;
import com.example.app.orders.api.OrderConfirmed;
import com.example.app.users.api.UserContact;

/**
 * Capa: mapper. Evento de otra funcionalidad + contacto → el email que se envía.
 *
 * Los textos viven aquí y no en el model porque dependen de los eventos de orders.api, y
 * el model solo conoce Java.
 */
public final class EmailMapper {

    private EmailMapper() {}

    public static EmailMessage orderConfirmed(UserContact contact, OrderConfirmed event) {
        return new EmailMessage(contact.email(), "Tu orden %s fue confirmada".formatted(event.orderId()), """
                Hola:

                Confirmamos tu orden %s. Total: %s.

                Gracias por tu compra.
                """.formatted(
                        event.orderId(), event.total().amount().toPlainString()));
    }

    public static EmailMessage orderCancelled(UserContact contact, OrderCancelled event) {
        String why = switch (event.reason()) {
            case REQUESTED -> "se canceló a petición tuya o del equipo de ventas";
            case EXPIRED -> "se canceló porque no se confirmó a tiempo";
        };
        return new EmailMessage(contact.email(), "Tu orden %s fue cancelada".formatted(event.orderId()), """
                Hola:

                Tu orden %s %s. No se te cobrará nada.
                """.formatted(
                        event.orderId(), why));
    }
}
