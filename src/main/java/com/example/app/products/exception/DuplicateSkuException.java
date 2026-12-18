package com.example.app.products.exception;

import com.example.app.shared.exception.ConflictException;
import java.util.Map;

/**
 * Capa: exception (Java puro). Ya existe un producto con ese SKU → 409.
 *
 * La lanza JpaProductRepository al traducir la violación de uk_products_sku. No se
 * comprueba antes con una consulta: entre la consulta y el INSERT otra petición podría crear el
 * mismo SKU, y la restricción única de la base de datos es la única garantía real.
 */
public class DuplicateSkuException extends ConflictException {

    private final String sku;

    public DuplicateSkuException(String sku, Throwable cause) {
        super("Ya existe un producto con el SKU " + sku, cause);
        this.sku = sku;
    }

    @Override
    public String title() {
        return "SKU repetido";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("sku", sku);
    }
}
