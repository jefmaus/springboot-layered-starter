package com.example.app.shared.exception;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Capa: exception (Java puro).
 *
 * La petición trae un dato con formato o valor no válido que Bean Validation no puede comprobar
 * por sí solo: un parámetro de paginación fuera de rango, un campo por el que no se puede ordenar,
 * un filtro con un valor desconocido... GlobalExceptionHandler la convierte en
 * 400 Bad Request con el mismo formato que los errores de validación del JSON:
 *   {"title": "Petición inválida", "detail": "Uno o más campos no son válidos", "errors": {"size": "..."}}
 *
 * No es una regla de negocio rota (eso es BusinessException, 422): es el cliente pidiendo
 * algo mal formado.
 */
public class InvalidRequestException extends ApplicationException {

    private final Map<String, String> errors;

    public InvalidRequestException(String field, String message) {
        this(Map.of(field, message));
    }

    /** errors: campo → mensaje; se conserva el orden en que llegan */
    public InvalidRequestException(Map<String, String> errors) {
        super("Petición inválida: " + errors);
        this.errors = Collections.unmodifiableMap(new LinkedHashMap<>(errors));
    }

    @Override
    public String title() {
        return "Petición inválida";
    }

    @Override
    public String detail() {
        return "Uno o más campos no son válidos";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("errors", errors);
    }
}
