package com.example.app.products.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.app.products.dto.CreateProductRequest;
import com.example.app.products.dto.ProductResponse;
import com.example.app.products.dto.ProductSummaryResponse;
import com.example.app.products.dto.UpdateProductRequest;
import com.example.app.products.exception.ProductNotFoundException;
import com.example.app.products.model.Product;
import com.example.app.products.model.ProductId;
import com.example.app.products.model.ProductSummary;
import com.example.app.products.model.ProductSummaryFilter;
import com.example.app.products.repository.ProductRepository;
import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.model.Money;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** El service orquesta: las reglas las prueba ProductTest y los permisos, ProductIntegrationTest. */
@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    private static final UUID ID = UUID.fromString("44444444-4444-4444-4444-444444444444");

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private ProductService service;

    private static Product stored() {
        return Product.restore(
                new ProductId(ID),
                "SKU-1",
                "Teclado",
                Money.of("10.00"),
                true,
                Instant.parse("2026-01-01T10:00:00Z"),
                0L);
    }

    @Test
    @DisplayName("createProduct: crea el model, lo guarda y devuelve el DTO")
    void creates() {
        ProductResponse response =
                service.createProduct(new CreateProductRequest("sku-1", "Teclado", new BigDecimal("10.00")));

        ArgumentCaptor<Product> saved = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(saved.capture());
        assertThat(saved.getValue().sku()).isEqualTo("SKU-1");
        assertThat(response.id()).isEqualTo(saved.getValue().id().toString());
        assertThat(response.active()).isTrue();
    }

    @Test
    @DisplayName("createProduct: si el model lo rechaza, no se guarda nada")
    void rejected() {
        assertThatThrownBy(() -> service.createProduct(new CreateProductRequest("SKU-1", "Teclado", BigDecimal.ZERO)))
                .isInstanceOf(BusinessException.class);
        verify(productRepository, never()).save(any());
    }

    @Test
    @DisplayName("getProduct: lo devuelve, o ProductNotFoundException si no existe")
    void get() {
        given(productRepository.findById(new ProductId(ID))).willReturn(Optional.of(stored()));
        assertThat(service.getProduct(ID).sku()).isEqualTo("SKU-1");

        UUID unknown = UUID.randomUUID();
        given(productRepository.findById(new ProductId(unknown))).willReturn(Optional.empty());
        assertThatThrownBy(() -> service.getProduct(unknown))
                .isInstanceOf(ProductNotFoundException.class)
                .satisfies(ex ->
                        assertThat(((ProductNotFoundException) ex).properties()).containsEntry("productId", unknown));
    }

    @Test
    @DisplayName("findProducts: arma el filtro y convierte la página en DTOs")
    void list() {
        PageQuery page = PageQuery.of(0, 10);
        ProductSummary summary = new ProductSummary(new ProductId(ID), "SKU-1", "Teclado", Money.of("10.00"), true);
        given(productRepository.findSummaries(new ProductSummaryFilter(true), page))
                .willReturn(PageResult.of(List.of(summary), page, 1));

        PageResult<ProductSummaryResponse> result = service.findProducts("true", page);

        assertThat(result.content())
                .containsExactly(
                        new ProductSummaryResponse(ID.toString(), "SKU-1", "Teclado", new BigDecimal("10.00"), true));
    }

    @Test
    @DisplayName("updateProduct: carga, aplica la regla del model y guarda")
    void updates() {
        given(productRepository.findById(new ProductId(ID))).willReturn(Optional.of(stored()));

        ProductResponse response =
                service.updateProduct(ID, new UpdateProductRequest("Teclado Pro", new BigDecimal("12.50"), false));

        assertThat(response.name()).isEqualTo("Teclado Pro");
        assertThat(response.price()).isEqualByComparingTo("12.50");
        assertThat(response.active()).isFalse();
        verify(productRepository).save(any());
    }
}
