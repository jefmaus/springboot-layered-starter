package com.example.app.products.repository.jpa;

import com.example.app.products.exception.DuplicateSkuException;
import com.example.app.products.model.Product;
import com.example.app.products.model.ProductId;
import com.example.app.products.model.ProductSummary;
import com.example.app.products.model.ProductSummaryFilter;
import com.example.app.products.repository.ProductRepository;
import com.example.app.shared.exception.ConcurrentUpdateException;
import com.example.app.shared.model.Money;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.pagination.SortOrder;
import com.example.app.shared.repository.jpa.JpaPaging;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

/** Capa: repository.jpa. Implementa ProductRepository con Spring Data y traduce sus errores. */
@Repository
public class JpaProductRepository implements ProductRepository {

    /** Nombre en el API → propiedad de ProductEntity. Cualquier otro campo responde 400. */
    private static final Map<String, String> SORTABLE_FIELDS = Map.of(
            "sku", "sku",
            "name", "name",
            "price", "price",
            "createdAt", "createdAt");

    /** Sin sort: por nombre, como un catálogo. */
    private static final List<SortOrder> DEFAULT_SORT = List.of(SortOrder.asc("name"));

    private final SpringDataProductRepository jpa;

    public JpaProductRepository(SpringDataProductRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Product> findById(ProductId id) {
        return jpa.findById(id.value()).map(ProductEntityMapper::toModel);
    }

    @Override
    public List<Product> findAllById(Collection<ProductId> ids) {
        return jpa.findAllById(ids.stream().map(ProductId::value).toList()).stream()
                .map(ProductEntityMapper::toModel)
                .toList();
    }

    @Override
    public Optional<Product> findBySku(String sku) {
        return jpa.findBySku(sku).map(ProductEntityMapper::toModel);
    }

    @Override
    public PageResult<ProductSummary> findSummaries(ProductSummaryFilter filter, PageQuery page) {
        Pageable pageable = JpaPaging.toPageable(page, SORTABLE_FIELDS, DEFAULT_SORT);
        return JpaPaging.toPageResult(
                jpa.findSummaries(filter.active(), pageable), page, JpaProductRepository::toSummary);
    }

    private static ProductSummary toSummary(ProductSummaryRow row) {
        return new ProductSummary(new ProductId(row.id()), row.sku(), row.name(), Money.of(row.price()), row.active());
    }

    @Override
    public void save(Product product) {
        try {
            jpa.saveAndFlush(ProductEntityMapper.toEntity(product));
        } catch (OptimisticLockingFailureException ex) {
            throw new ConcurrentUpdateException("product", product.id().value(), ex);
        } catch (DataIntegrityViolationException ex) {
            // La única restricción que un producto válido puede romper es la del SKU único (uk_products_sku).
            throw new DuplicateSkuException(product.sku(), ex);
        }
    }
}
