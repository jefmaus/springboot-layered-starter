package com.example.app.orders.exception;

import com.example.app.shared.exception.NotFoundException;
import java.util.Map;
import java.util.UUID;

/**
 * Capa: exception (Java puro).
 *
 * La orden pedida no existe. La lanza el service cuando el repository no encuentra la fila, y
 * GlobalExceptionHandler la convierte en 404 Not Found por heredar de
 * NotFoundException. El id buscado viaja en la respuesta como orderId.
 */
public class OrderNotFoundException extends NotFoundException {

    private final UUID orderId;

    public OrderNotFoundException(UUID orderId) {
        super("No existe la orden " + orderId);
        this.orderId = orderId;
    }

    @Override
    public String title() {
        return "Orden no encontrada";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("orderId", orderId);
    }
}
