package com.example.app.products.repository;

import com.example.app.products.model.Product;
import com.example.app.products.model.ProductId;
import com.example.app.products.model.ProductSummary;
import com.example.app.products.model.ProductSummaryFilter;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Capa: repository (el contrato, en Java puro). Solo los métodos que el service necesita.
 *
 * La implementación (repository.jpa.JpaProductRepository) traduce sus errores:
 * ConcurrentUpdateException (bloqueo optimista) y DuplicateSkuException
 * (SKU repetido).
 */
public interface ProductRepository {

    Optional<Product> findById(ProductId id);

    /** Los productos con esos ids que existen; los demás no aparecen en la lista. */
    List<Product> findAllById(Collection<ProductId> ids);

    /** sku: en mayúsculas, como lo guarda Product.create */
    Optional<Product> findBySku(String sku);

    /**
     * Una página del listado. Orden por defecto: name ascendente. Campos ordenables:
     * sku, name, price y createdAt.
     *
     * Lanza InvalidRequestException si se ordena por otro campo
     */
    PageResult<ProductSummary> findSummaries(ProductSummaryFilter filter, PageQuery page);

    void save(Product product);
}
