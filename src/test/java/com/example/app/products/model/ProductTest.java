package com.example.app.products.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.model.Money;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Las reglas del producto, en Java puro: sin Spring ni base de datos. */
class ProductTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    @DisplayName("Un producto nuevo está activo, con el SKU en mayúsculas y el nombre sin espacios sobrantes")
    void create() {
        Product product = Product.create(" sku-1 ", "  Teclado ", Money.of("10.00"), NOW);

        assertThat(product.sku()).isEqualTo("SKU-1");
        assertThat(product.name()).isEqualTo("Teclado");
        assertThat(product.price()).isEqualTo(Money.of("10.00"));
        assertThat(product.isActive()).isTrue();
        assertThat(product.isAvailable()).isTrue();
        assertThat(product.createdAt()).isEqualTo(NOW);
        assertThat(product.version()).isNull();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    @DisplayName("Sin SKU o sin nombre → BusinessException")
    void requiresSkuAndName(String blank) {
        assertThatThrownBy(() -> Product.create(blank, "Teclado", Money.of("1"), NOW))
                .isInstanceOf(BusinessException.class)
                .hasMessage("El producto debe tener un SKU");
        assertThatThrownBy(() -> Product.create("SKU-1", blank, Money.of("1"), NOW))
                .isInstanceOf(BusinessException.class)
                .hasMessage("El producto debe tener un nombre");
    }

    @Test
    @DisplayName("Un precio de cero → BusinessException, al crear y al editar (uno negativo ya lo rechaza Money)")
    void pricePositive() {
        String price = "0";
        assertThatThrownBy(() -> Product.create("SKU-1", "Teclado", Money.of(price), NOW))
                .isInstanceOf(BusinessException.class)
                .hasMessage("El precio del producto debe ser mayor que cero");

        Product product = Product.create("SKU-1", "Teclado", Money.of("10"), NOW);
        assertThatThrownBy(() -> product.update("Teclado", Money.of(price), true))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> product.update("Teclado", null, true)).isInstanceOf(BusinessException.class);
        assertThat(product.price()).as("si la regla falla, nada cambia").isEqualTo(Money.of("10"));
    }

    @Test
    @DisplayName("update cambia nombre, precio y si está activo; uno inactivo no se puede pedir")
    void update() {
        Product product = Product.create("SKU-1", "Teclado", Money.of("10"), NOW);

        product.update("Teclado mecánico", Money.of("89.00"), false);

        assertThat(product.name()).isEqualTo("Teclado mecánico");
        assertThat(product.price()).isEqualTo(Money.of("89.00"));
        assertThat(product.isAvailable()).isFalse();
        assertThat(product.sku()).as("el SKU no cambia").isEqualTo("SKU-1");
    }

    @Test
    @DisplayName("restore no vuelve a validar, y la igualdad es por id")
    void restoreAndEquality() {
        ProductId id = ProductId.newId();
        Product a = Product.restore(id, "SKU-1", "Teclado", Money.of("10"), false, NOW, 3L);
        Product b = Product.restore(id, "SKU-2", "Otro", Money.of("20"), true, NOW, 4L);

        assertThat(a)
                .isEqualTo(b)
                .hasSameHashCodeAs(b)
                .isNotEqualTo(Product.create("SKU-1", "Teclado", Money.of("10"), NOW));
        assertThat(a.version()).isEqualTo(3L);
        assertThat(a.toString()).contains(id.toString(), "SKU-1");
        assertThat(id.toString()).isEqualTo(id.value().toString());
        assertThatThrownBy(() -> new ProductId(null)).isInstanceOf(NullPointerException.class);
    }
}
