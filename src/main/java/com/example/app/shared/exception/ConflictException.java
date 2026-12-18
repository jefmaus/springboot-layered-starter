package com.example.app.shared.exception;

/**
 * Capa: exception (Java puro).
 *
 * La petición choca con el estado actual del recurso: un cambio de estado no permitido o una
 * modificación concurrente detectada por el bloqueo optimista. GlobalExceptionHandler la
 * convierte en 409 Conflict.
 */
public abstract class ConflictException extends ApplicationException {

    protected ConflictException(String message) {
        super(message);
    }

    protected ConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
