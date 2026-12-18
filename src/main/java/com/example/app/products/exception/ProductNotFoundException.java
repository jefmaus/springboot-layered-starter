package com.example.app.products.exception;

import com.example.app.shared.exception.NotFoundException;
import java.util.Map;
import java.util.UUID;

/** Capa: exception (Java puro). El producto pedido no existe → 404. */
public class ProductNotFoundException extends NotFoundException {

    private final UUID productId;

    public ProductNotFoundException(UUID productId) {
        super("No existe el producto " + productId);
        this.productId = productId;
    }

    @Override
    public String title() {
        return "Producto no encontrado";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("productId", productId);
    }
}
