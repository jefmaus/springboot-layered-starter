package com.example.app.notifications.exception;

import com.example.app.shared.exception.ExternalServiceException;

/**
 * Capa: exception (Java puro). El proveedor de email no aceptó el mensaje, ni siquiera después de
 * los reintentos.
 *
 * La lanza client.http.HttpEmailClient, traduciendo la excepción de la librería HTTP. En
 * un listener, hace que Spring Modulith deje el evento como FAILED para reintentarlo más tarde. El
 * mensaje no incluye el destinatario (dato personal).
 */
public class EmailDeliveryException extends ExternalServiceException {

    public EmailDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }

    @Override
    public String title() {
        return "No se pudo enviar el email";
    }
}
