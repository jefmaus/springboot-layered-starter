package com.example.app.products.mapper;

import com.example.app.products.api.CatalogProduct;
import com.example.app.products.dto.ProductResponse;
import com.example.app.products.dto.ProductSummaryResponse;
import com.example.app.products.model.Product;
import com.example.app.products.model.ProductSummary;
import com.example.app.products.model.ProductSummaryFilter;
import com.example.app.shared.exception.InvalidRequestException;
import java.util.Locale;

/** Capa: mapper. Model (y sus vistas *Summary) → DTO y API pública; parámetros de la URL → filtro. */
public final class ProductMapper {

    private ProductMapper() {}

    public static ProductResponse toResponse(Product product) {
        return new ProductResponse(
                product.id().toString(),
                product.sku(),
                product.name(),
                product.price().amount(),
                product.isActive(),
                product.createdAt());
    }

    public static ProductSummaryResponse toSummaryResponse(ProductSummary summary) {
        return new ProductSummaryResponse(
                summary.id().toString(),
                summary.sku(),
                summary.name(),
                summary.price().amount(),
                summary.active());
    }

    /** La vista que ven las demás funcionalidades (products.api). */
    public static CatalogProduct toCatalogProduct(Product product) {
        return new CatalogProduct(product.id().value(), product.sku(), product.name(), product.price());
    }

    /**
     * ?active=true|false; vacío = todos.
     *
     * Lanza InvalidRequestException si no es true ni false (400)
     */
    public static ProductSummaryFilter toSummaryFilter(String active) {
        if (active == null || active.isBlank()) {
            return ProductSummaryFilter.none();
        }
        return switch (active.trim().toLowerCase(Locale.ROOT)) {
            case "true" -> new ProductSummaryFilter(true);
            case "false" -> new ProductSummaryFilter(false);
            default -> throw new InvalidRequestException("active", "valores permitidos: true, false");
        };
    }
}
