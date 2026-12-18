package com.example.app.products.service;

import com.example.app.products.api.CatalogProduct;
import com.example.app.products.api.ProductCatalog;
import com.example.app.products.mapper.ProductMapper;
import com.example.app.products.model.Product;
import com.example.app.products.model.ProductId;
import com.example.app.products.repository.ProductRepository;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Capa: service. Implementa la API pública ProductCatalog para las demás funcionalidades.
 *
 * Separada de ProductService porque sus clientes son otros: aquel atiende al API REST
 * con DTOs; este, a código de otras funcionalidades con los tipos de products.api.
 *
 * Basta con estar autenticado: el catálogo no tiene datos personales y lo consultan tanto
 * peticiones de clientes (crear una orden) como procesos internos (RunAs.system). Si se
 * llama dentro de una transacción (la de OrderService.createOrder), se une a ella.
 */
@Service
public class ProductCatalogService implements ProductCatalog {

    private final ProductRepository productRepository;

    public ProductCatalogService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public Map<UUID, CatalogProduct> findAvailable(Collection<UUID> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }
        return productRepository
                .findAllById(productIds.stream().map(ProductId::new).toList())
                .stream()
                .filter(Product::isAvailable)
                .map(ProductMapper::toCatalogProduct)
                .collect(Collectors.toUnmodifiableMap(CatalogProduct::id, Function.identity()));
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public Optional<CatalogProduct> findAvailableBySku(String sku) {
        return productRepository
                .findBySku(sku.trim().toUpperCase(Locale.ROOT))
                .filter(Product::isAvailable)
                .map(ProductMapper::toCatalogProduct);
    }
}
