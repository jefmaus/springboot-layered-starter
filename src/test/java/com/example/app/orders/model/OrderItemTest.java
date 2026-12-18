package com.example.app.orders.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.model.Money;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OrderItemTest {

    private static final UUID PRODUCT = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Test
    @DisplayName("Subtotal = precio × cantidad")
    void subtotal() {
        OrderItem item = new OrderItem(PRODUCT, "Teclado", 3, Money.of("10.50"));

        assertThat(item.subtotal()).isEqualTo(Money.of("31.50"));
    }

    @Test
    @DisplayName("La cantidad debe ser mayor que cero")
    void quantityMustBePositive() {
        assertThatThrownBy(() -> new OrderItem(PRODUCT, "Teclado", 0, Money.of("10")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("La cantidad debe ser mayor que cero (producto " + PRODUCT + ")");
    }

    @Test
    @DisplayName("El precio debe ser mayor que cero")
    void priceMustBePositive() {
        assertThatThrownBy(() -> new OrderItem(PRODUCT, "Teclado", 1, Money.ZERO))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("precio unitario");
    }

    @Test
    @DisplayName("El producto necesita id y nombre")
    void productNeedsIdAndName() {
        assertThatThrownBy(() -> new OrderItem(null, "Teclado", 1, Money.of("10")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> new OrderItem(PRODUCT, null, 1, Money.of("10")))
                .isInstanceOf(BusinessException.class);
    }
}
