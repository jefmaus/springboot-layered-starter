package com.example.app.products.repository.jpa;

import com.example.app.products.entity.ProductEntity;
import com.example.app.products.model.Product;
import com.example.app.products.model.ProductId;
import com.example.app.shared.model.Money;

/** Capa: repository.jpa. Entity ⇄ model. Al leer usa Product.restore: lo guardado ya era válido. */
final class ProductEntityMapper {

    private ProductEntityMapper() {}

    static ProductEntity toEntity(Product product) {
        return new ProductEntity(
                product.id().value(),
                product.sku(),
                product.name(),
                product.price().amount(),
                product.isActive(),
                product.createdAt(),
                product.version());
    }

    static Product toModel(ProductEntity entity) {
        return Product.restore(
                new ProductId(entity.getId()),
                entity.getSku(),
                entity.getName(),
                Money.of(entity.getPrice()),
                entity.isActive(),
                entity.getCreatedAt(),
                entity.getVersion());
    }
}
