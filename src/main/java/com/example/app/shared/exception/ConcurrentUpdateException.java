package com.example.app.shared.exception;

import java.util.Map;

/**
 * Capa: exception (Java puro).
 *
 * Otra petición cambió el recurso entre que esta lo leyó y lo guardó (lo detecta el bloqueo
 * optimista, con la columna version). No es una regla de negocio rota, por eso hereda de
 * ConflictException (409 Conflict) y no de BusinessException.
 *
 * Es una sola para todas las funcionalidades porque el error es el mismo en todas: solo cambia
 * el recurso. La lanza la implementación de cada repository (JpaOrderRepository...) al
 * traducir la excepción de Spring; así ni el service ni el controller dependen de la tecnología de
 * persistencia. Las excepciones de negocio sí son de cada funcionalidad
 * (InvalidOrderStateException).
 */
public class ConcurrentUpdateException extends ConflictException {

    private final String resource;
    private final Object id;

    /**
     * resource: el tipo de recurso en el API ("order", "product", "user")
     * id: el id del recurso
     */
    public ConcurrentUpdateException(String resource, Object id, Throwable cause) {
        super("El recurso " + resource + " " + id + " fue modificado por otra petición simultánea", cause);
        this.resource = resource;
        this.id = id;
    }

    @Override
    public String title() {
        return "El recurso cambió mientras se procesaba";
    }

    /** Al cliente no le sirve el detalle técnico: le sirve saber qué hacer. */
    @Override
    public String detail() {
        return "Otra petición lo modificó al mismo tiempo. Vuelve a consultarlo e inténtalo de nuevo.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("resource", resource, "id", String.valueOf(id));
    }
}
