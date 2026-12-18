package com.example.app.products.repository.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.products.exception.DuplicateSkuException;
import com.example.app.products.model.Product;
import com.example.app.products.model.ProductId;
import com.example.app.products.model.ProductSummary;
import com.example.app.products.model.ProductSummaryFilter;
import com.example.app.products.repository.ProductRepository;
import com.example.app.shared.exception.ConcurrentUpdateException;
import com.example.app.shared.exception.InvalidRequestException;
import com.example.app.shared.model.Money;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.pagination.SortOrder;
import com.example.app.shared.repository.jpa.JpaAuditingConfig;
import com.example.app.support.PostgresTestcontainer;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.jdbc.Sql;

/** JpaProductRepository contra PostgreSQL: mapeo, traducción de errores y el listado. */
@DataJpaTest
@Sql(statements = "delete from products")
@Import({JpaProductRepository.class, JpaAuditingConfig.class, PostgresTestcontainer.class})
@WithMockUser("test-repository") // la auditoría (created_by, updated_by) necesita a alguien
class JpaProductRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private ProductRepository repository;

    @Autowired
    private EntityManager entityManager;

    private Product save(String sku, String name, String price, boolean active) {
        Product product = Product.create(sku, name, Money.of(price), T0);
        if (!active) {
            product.update(name, Money.of(price), false);
        }
        repository.save(product);
        entityManager.flush();
        entityManager.clear();
        return product;
    }

    @Test
    @DisplayName("Guarda y lee: el model sale igual, con su versión; también por SKU y por varios ids")
    void roundTrip() {
        Product keyboard = save("SKU-1", "Teclado", "10.00", true);
        Product mouse = save("SKU-2", "Ratón", "5.00", false);

        Product read = repository.findById(keyboard.id()).orElseThrow();
        assertThat(read.sku()).isEqualTo("SKU-1");
        assertThat(read.price()).isEqualTo(Money.of("10.00"));
        assertThat(read.createdAt()).isEqualTo(T0);
        assertThat(read.version()).isZero();
        assertThat(repository.findBySku("SKU-2")).map(Product::isActive).contains(false);
        assertThat(repository.findAllById(List.of(keyboard.id(), mouse.id(), new ProductId(UUID.randomUUID()))))
                .extracting(Product::sku)
                .containsExactlyInAnyOrder("SKU-1", "SKU-2");
    }

    @Test
    @DisplayName("Un SKU repetido → DuplicateSkuException (la restricción uk_products_sku)")
    void duplicateSku() {
        save("SKU-1", "Teclado", "10.00", true);

        assertThatThrownBy(() -> repository.save(Product.create("sku-1", "Otro", Money.of("1"), T0)))
                .isInstanceOf(DuplicateSkuException.class)
                .hasMessageContaining("SKU-1");
    }

    @Test
    @DisplayName("Guardar con una versión vieja → ConcurrentUpdateException")
    void staleVersion() {
        Product product = save("SKU-1", "Teclado", "10.00", true);
        Product first = repository.findById(product.id()).orElseThrow();
        first.update("Teclado 2", Money.of("11"), true);
        repository.save(first);
        entityManager.clear();

        Product stale = Product.restore(product.id(), "SKU-1", "Teclado 3", Money.of("12"), true, T0, 0L);
        assertThatThrownBy(() -> repository.save(stale)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    @DisplayName("Listado: por nombre por defecto, filtro active, orden por precio y campo no permitido → 400")
    void summaries() {
        save("SKU-C", "Cable", "4.99", false);
        save("SKU-B", "Teclado", "89.00", true);
        save("SKU-A", "Ratón", "24.50", true);

        PageResult<ProductSummary> all = repository.findSummaries(ProductSummaryFilter.none(), PageQuery.of(0, 10));
        assertThat(all.content()).extracting(ProductSummary::name).containsExactly("Cable", "Ratón", "Teclado");
        assertThat(all.totalElements()).isEqualTo(3);

        PageResult<ProductSummary> active =
                repository.findSummaries(new ProductSummaryFilter(true), PageQuery.of(0, 1, SortOrder.desc("price")));
        assertThat(active.content()).extracting(ProductSummary::sku).containsExactly("SKU-B");
        assertThat(active.totalElements()).isEqualTo(2);

        assertThat(repository
                        .findSummaries(new ProductSummaryFilter(false), PageQuery.of(0, 10))
                        .content())
                .extracting(ProductSummary::active)
                .containsExactly(false);

        assertThatThrownBy(() -> repository.findSummaries(
                        ProductSummaryFilter.none(), PageQuery.of(0, 10, SortOrder.asc("version"))))
                .isInstanceOf(InvalidRequestException.class);
    }
}
