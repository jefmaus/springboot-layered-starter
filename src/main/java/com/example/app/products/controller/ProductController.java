package com.example.app.products.controller;

import com.example.app.products.dto.CreateProductRequest;
import com.example.app.products.dto.ProductResponse;
import com.example.app.products.dto.ProductSummaryResponse;
import com.example.app.products.dto.UpdateProductRequest;
import com.example.app.products.service.ProductService;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Capa: controller. HTTP ⇄ ProductService.
 *
 *   POST /api/products        → createProduct   (ADMIN)
 *   GET  /api/products        → findProducts    (paginado: page, size, sort, active)
 *   GET  /api/products/{id}   → getProduct
 *   PUT  /api/products/{id}   → updateProduct   (ADMIN)
 */
@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductResponse> createProduct(@Valid @RequestBody CreateProductRequest request) {
        ProductResponse created = productService.createProduct(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    /** ?page=0&size=20&sort=price,desc&active=true. */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'CONSULTANT', 'CUSTOMER')")
    public PageResult<ProductSummaryResponse> findProducts(
            PageQuery page, @RequestParam(required = false) String active) {
        return productService.findProducts(active, page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'CONSULTANT', 'CUSTOMER')")
    public ProductResponse getProduct(@PathVariable UUID id) {
        return productService.getProduct(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse updateProduct(@PathVariable UUID id, @Valid @RequestBody UpdateProductRequest request) {
        return productService.updateProduct(id, request);
    }
}
