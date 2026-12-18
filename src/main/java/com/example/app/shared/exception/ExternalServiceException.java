package com.example.app.shared.exception;

/**
 * Capa: exception (Java puro).
 *
 * Un sistema externo (un proveedor de email, de pagos...) falló o no respondió a tiempo. No es
 * culpa del cliente ni una regla rota: GlobalExceptionHandler la convierte en
 * 502 Bad Gateway.
 *
 * La lanza la implementación de un client (<funcionalidad>.client.http) después de agotar
 * los reintentos, traduciendo la excepción de la librería HTTP, como hace repository.jpa
 * con las de la base de datos. Si la llamada ocurre en un listener de eventos, no llega a HTTP:
 * el evento queda pendiente y se reintenta más tarde (ADR 0007).
 */
public abstract class ExternalServiceException extends ApplicationException {

    protected ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
    }

    /** Al cliente no le sirve el detalle técnico del otro sistema: le sirve saber qué hacer. */
    @Override
    public String detail() {
        return "Un servicio externo no respondió como se esperaba. Inténtalo de nuevo en unos minutos.";
    }
}
