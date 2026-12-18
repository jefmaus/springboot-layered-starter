package com.example.app.products.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.app.products.api.CatalogProduct;
import com.example.app.products.model.Product;
import com.example.app.products.repository.ProductRepository;
import com.example.app.shared.model.Money;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** La API pública del catálogo: solo lo que se puede vender, con los tipos de products.api. */
@ExtendWith(MockitoExtension.class)
class ProductCatalogServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private ProductCatalogService catalog;

    @Test
    @DisplayName("findAvailable: solo los activos; un id desconocido o un producto retirado no aparecen")
    void onlyAvailable() {
        Product active = Product.create("SKU-1", "Teclado", Money.of("10"), NOW);
        Product retired = Product.create("SKU-2", "Cable", Money.of("5"), NOW);
        retired.update("Cable", Money.of("5"), false);
        given(productRepository.findAllById(org.mockito.ArgumentMatchers.anyList()))
                .willReturn(List.of(active, retired));

        var found =
                catalog.findAvailable(Set.of(active.id().value(), retired.id().value()));

        assertThat(found)
                .containsOnlyKeys(active.id().value())
                .containsValue(new CatalogProduct(active.id().value(), "SKU-1", "Teclado", Money.of("10")));
    }

    @Test
    @DisplayName("findAvailable sin ids: no consulta nada")
    void emptyRequest() {
        assertThat(catalog.findAvailable(List.of())).isEmpty();
        verifyNoInteractions(productRepository);
    }

    @Test
    @DisplayName("findAvailableBySku: busca en mayúsculas y descarta el retirado")
    void bySku() {
        Product active = Product.create("SKU-1", "Teclado", Money.of("10"), NOW);
        Product retired = Product.create("SKU-2", "Cable", Money.of("5"), NOW);
        retired.update("Cable", Money.of("5"), false);
        given(productRepository.findBySku("SKU-1")).willReturn(Optional.of(active));
        given(productRepository.findBySku("SKU-2")).willReturn(Optional.of(retired));

        assertThat(catalog.findAvailableBySku(" sku-1 "))
                .map(CatalogProduct::name)
                .contains("Teclado");
        assertThat(catalog.findAvailableBySku("sku-2")).isEmpty();
    }
}
