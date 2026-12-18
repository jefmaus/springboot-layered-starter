package com.example.app.shared.pagination;

import java.util.Objects;

/**
 * Capa: pagination (Java puro). Un criterio de orden: ?sort=createdAt,desc.
 *
 * property es el nombre que ve el cliente del API, no el de la columna ni el de la entity.
 * Cada repository traduce los nombres que permite ordenar y rechaza el resto (ver JpaPaging).
 */
public record SortOrder(String property, Direction direction) {

    public SortOrder {
        Objects.requireNonNull(property, "property");
        Objects.requireNonNull(direction, "direction");
        if (property.isBlank()) {
            throw new IllegalArgumentException("property no puede estar vacío");
        }
    }

    public static SortOrder asc(String property) {
        return new SortOrder(property, Direction.ASC);
    }

    public static SortOrder desc(String property) {
        return new SortOrder(property, Direction.DESC);
    }
}
