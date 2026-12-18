package com.example.app.shared.exception;

/**
 * Capa: exception (Java puro).
 *
 * Lo pedido no existe. No es una regla de negocio rota, por eso no hereda de
 * BusinessException. GlobalExceptionHandler la convierte en 404 Not Found.
 *
 * Cada funcionalidad tiene la suya (OrderNotFoundException, CustomerNotFoundException...),
 * con su título y el id buscado en properties().
 */
public abstract class NotFoundException extends ApplicationException {

    protected NotFoundException(String message) {
        super(message);
    }
}
