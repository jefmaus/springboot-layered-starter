package com.example.app.orders.exception;

import com.example.app.shared.exception.BusinessException;
import java.util.Map;
import java.util.UUID;

/**
 * Capa: exception (Java puro). Una línea pide un producto que no existe o que ya no se vende → 422.
 *
 * No es un 404: el recurso de la petición es la orden, y lo que falla es una regla al crearla
 * (solo se pide lo que está en el catálogo).
 */
public class ProductNotAvailableException extends BusinessException {

    private final UUID productId;

    public ProductNotAvailableException(UUID productId) {
        super("El producto " + productId + " no existe o no está disponible");
        this.productId = productId;
    }

    @Override
    public String title() {
        return "Producto no disponible";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("productId", productId);
    }
}
