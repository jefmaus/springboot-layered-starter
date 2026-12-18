package com.example.app.products.model;

/**
 * Capa: model. Los filtros del listado de productos.
 *
 * active: solo los activos (true), solo los inactivos (false) o todos (null)
 */
public record ProductSummaryFilter(Boolean active) {

    /** Sin filtros: todos los productos. */
    public static ProductSummaryFilter none() {
        return new ProductSummaryFilter(null);
    }
}
