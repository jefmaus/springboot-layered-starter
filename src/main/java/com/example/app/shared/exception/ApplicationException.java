package com.example.app.shared.exception;

import java.util.Map;

/**
 * Capa: exception (Java puro). La raíz de todas las excepciones propias de la aplicación.
 *
 * Ninguna funcionalidad lanza esta clase directamente: hereda de una de sus seis hijas, y la
 * hija elige el código HTTP sin que la excepción sepa nada de HTTP:
 *
 *   Clase base                HTTP  Cuándo
 *   InvalidRequestException   400   un parámetro con formato o valor no válido (página, orden, filtro)
 *   ForbiddenException        403   el usuario no puede hacer eso con este recurso
 *   NotFoundException         404   lo pedido no existe
 *   ConflictException         409   choca con el estado actual (estado inválido, cambio concurrente)
 *   BusinessException         422   se rompe una regla de negocio
 *   ExternalServiceException  502   otro sistema falló o no respondió
 *
 * Así GlobalExceptionHandler no conoce ninguna funcionalidad: una funcionalidad nueva crea sus
 * excepciones heredando de estas seis y el handler ya sabe qué responder. Cada excepción concreta decide:
 *   - title(): el title del ProblemDetail ("Orden no encontrada").
 *   - detail(): el detail; por defecto, el mensaje.
 *   - properties(): campos extra del JSON (orderId, currentStatus...).
 */
public abstract class ApplicationException extends RuntimeException {

    protected ApplicationException(String message) {
        super(message);
    }

    protected ApplicationException(String message, Throwable cause) {
        super(message, cause);
    }

    /** Título corto y estable del problema; va al campo title de la respuesta. */
    public abstract String title();

    /** Explicación para el cliente; va al campo detail. Por defecto, el mensaje. */
    public String detail() {
        return getMessage();
    }

    /**
     * Campos extra que se añaden a la respuesta. Por defecto, ninguno. Con más de un campo usa un
     * LinkedHashMap: Map.of no garantiza el orden y el JSON cambiaría entre ejecuciones.
     */
    public Map<String, Object> properties() {
        return Map.of();
    }
}
