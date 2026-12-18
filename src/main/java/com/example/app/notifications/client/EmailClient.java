package com.example.app.notifications.client;

import com.example.app.notifications.model.EmailMessage;

/**
 * Capa: client (el contrato, en Java puro). Enviar un email, sin decir cómo.
 *
 * Es para un sistema externo lo que repository es para la base de datos: el service usa
 * esta interfaz y la tecnología vive en un subpaquete, que se cambia sin tocar el service.
 *   - client.http.HttpEmailClient: llama por HTTP al proveedor
 *     (app.notifications.email.enabled=true; en desarrollo, Mailpit).
 *   - client.log.LoggingEmailClient: solo lo escribe en el log (sin configurar, la opción
 *     por defecto: producción no envía nada hasta que alguien configura el proveedor).
 */
public interface EmailClient {

    /**
     * Lanza EmailDeliveryException si el proveedor no lo
     *   acepta después de los reintentos
     */
    void send(EmailMessage message);
}
