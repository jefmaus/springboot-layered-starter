package com.example.app.orders.model;

import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.model.Money;
import java.util.Objects;
import java.util.UUID;

/**
 * Capa: model (Java puro).
 *
 * Una línea de la orden: producto, cantidad y precio unitario. Solo existe dentro de una
 * Order. Reglas que comprueba al construirse:
 *   - el producto tiene id y nombre;
 *   - la cantidad es mayor que cero;
 *   - el precio unitario es mayor que cero.
 *
 * El DTO de entrada solo comprueba que los campos lleguen. Si la cantidad tiene sentido lo
 * decide esta clase, en un solo sitio.
 */
public record OrderItem(UUID productId, String productName, int quantity, Money unitPrice) {

    public OrderItem {
        if (productId == null) {
            throw new BusinessException("La línea debe tener un id de producto");
        }
        if (productName == null || productName.isBlank()) {
            throw new BusinessException("La línea debe tener un nombre de producto");
        }
        if (quantity <= 0) {
            throw new BusinessException("La cantidad debe ser mayor que cero (producto " + productId + ")");
        }
        Objects.requireNonNull(unitPrice, "El precio unitario no puede ser nulo");
        if (!unitPrice.isPositive()) {
            throw new BusinessException("El precio unitario debe ser mayor que cero (producto " + productId + ")");
        }
    }

    /** Subtotal = precio unitario × cantidad. */
    public Money subtotal() {
        return unitPrice.multiply(quantity);
    }
}
