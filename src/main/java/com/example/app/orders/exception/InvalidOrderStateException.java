package com.example.app.orders.exception;

import com.example.app.shared.exception.ConflictException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Capa: exception (Java puro).
 *
 * Cambio de estado no permitido, por ejemplo confirmar una orden cancelada. La lanza
 * Order y GlobalExceptionHandler la convierte en 409 Conflict por heredar
 * de ConflictException. La respuesta incluye currentStatus y targetStatus.
 *
 * Guarda los estados como texto, no como OrderStatus. Así el paquete exception no
 * depende del paquete model, y el handler puede leer la excepción sin conocer el model.
 */
public class InvalidOrderStateException extends ConflictException {

    private final String currentStatus;
    private final String targetStatus;

    public InvalidOrderStateException(UUID orderId, String currentStatus, String targetStatus) {
        super("La orden %s no puede pasar de %s a %s".formatted(orderId, currentStatus, targetStatus));
        this.currentStatus = currentStatus;
        this.targetStatus = targetStatus;
    }

    @Override
    public String title() {
        return "Cambio de estado no permitido";
    }

    @Override
    public Map<String, Object> properties() {
        Map<String, Object> properties = new LinkedHashMap<>(); // orden estable en el JSON
        properties.put("currentStatus", currentStatus);
        properties.put("targetStatus", targetStatus);
        return properties;
    }
}
