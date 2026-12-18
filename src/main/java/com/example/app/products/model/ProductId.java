package com.example.app.products.model;

import java.util.Objects;
import java.util.UUID;

/** Capa: model. El id de un producto, tipado para no confundirlo con el de una orden o un usuario. */
public record ProductId(UUID value) {

    public ProductId {
        Objects.requireNonNull(value, "El id del producto no puede ser nulo");
    }

    /** El id lo decide la aplicación al crear el producto, no la base de datos. */
    public static ProductId newId() {
        return new ProductId(UUID.randomUUID());
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
