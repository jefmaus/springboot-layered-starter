package com.example.app.products.service;

import com.example.app.products.dto.CreateProductRequest;
import com.example.app.products.dto.ProductResponse;
import com.example.app.products.dto.ProductSummaryResponse;
import com.example.app.products.dto.UpdateProductRequest;
import com.example.app.products.exception.ProductNotFoundException;
import com.example.app.products.mapper.ProductMapper;
import com.example.app.products.model.Product;
import com.example.app.products.model.ProductId;
import com.example.app.products.repository.ProductRepository;
import com.example.app.shared.model.Money;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Capa: service. Los casos de uso del catálogo para el API REST.
 *
 *   Método                        Quién
 *   createProduct, updateProduct  ADMIN
 *   getProduct, findProducts      ADMIN, CONSULTANT y CUSTOMER
 *
 * Las demás funcionalidades no usan esta clase: usan products.api.ProductCatalog
 * (ProductCatalogService).
 */
@Service
public class ProductService {

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    /**
     * Lanza BusinessException si el precio no es positivo
     * Lanza DuplicateSkuException si ya existe un producto con ese SKU
     */
    @Transactional
    public ProductResponse createProduct(CreateProductRequest request) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Product product = Product.create(request.sku(), request.name(), Money.of(request.price()), now);
        productRepository.save(product);
        return ProductMapper.toResponse(product);
    }

    /** Lanza ProductNotFoundException si no existe */
    @Transactional(readOnly = true)
    public ProductResponse getProduct(UUID id) {
        return ProductMapper.toResponse(load(id));
    }

    /**
     * Camino de solo lectura: una página de resúmenes.
     *
     * active: true, false o null (todos)
     * Lanza InvalidRequestException si el filtro o el orden no son válidos
     */
    @Transactional(readOnly = true)
    public PageResult<ProductSummaryResponse> findProducts(String active, PageQuery page) {
        return productRepository
                .findSummaries(ProductMapper.toSummaryFilter(active), page)
                .map(ProductMapper::toSummaryResponse);
    }

    /**
     * Cambia nombre, precio y si está activo. Las órdenes ya creadas no cambian: guardan una copia.
     *
     * Lanza ProductNotFoundException si no existe
     * Lanza BusinessException si el precio no es positivo
     * Lanza ConcurrentUpdateException si otra petición lo cambió a la vez
     */
    @Transactional
    public ProductResponse updateProduct(UUID id, UpdateProductRequest request) {
        Product product = load(id);
        product.update(request.name(), Money.of(request.price()), request.active());
        productRepository.save(product);
        return ProductMapper.toResponse(product);
    }

    private Product load(UUID id) {
        return productRepository.findById(new ProductId(id)).orElseThrow(() -> new ProductNotFoundException(id));
    }
}
