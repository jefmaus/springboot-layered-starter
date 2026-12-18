package com.example.app.orders.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.orders.dto.OrderItemRequest;
import com.example.app.orders.dto.OrderResponse;
import com.example.app.orders.exception.ProductNotAvailableException;
import com.example.app.orders.model.Order;
import com.example.app.orders.model.OrderItem;
import com.example.app.products.api.CatalogProduct;
import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.model.Money;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El mapper DTO ⇄ model solo copia. La conversión fila ⇄ model se prueba en
 * repository.jpa.OrderEntityMapperTest.
 */
class OrderMapperTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private static Order confirmedOrder() {
        Order order = Order.create(
                UUID.randomUUID(),
                List.of(
                        new OrderItem(UUID.randomUUID(), "Teclado", 2, Money.of("10.00")),
                        new OrderItem(UUID.randomUUID(), "Monitor", 1, Money.of("150.50"))),
                NOW);
        order.confirm();
        return order;
    }

    @Test
    @DisplayName("La respuesta lleva el subtotal de cada línea y el total que calculó el model")
    void responseCarriesTotals() {
        Order order = confirmedOrder();

        OrderResponse response = OrderMapper.toResponse(order);

        assertThat(response.id()).isEqualTo(order.id().toString());
        assertThat(response.status()).isEqualTo("CONFIRMED");
        assertThat(response.items().getFirst().subtotal()).isEqualByComparingTo("20.00");
        assertThat(response.total()).isEqualByComparingTo("170.50");
    }

    @Test
    @DisplayName(
            "Al pasar de DTO a model, nombre y precio salen del catálogo y la regla de la cantidad la aplica OrderItem")
    void requestLinesGoThroughModelRules() {
        CatalogProduct keyboard = new CatalogProduct(UUID.randomUUID(), "SKU-1", "Teclado", Money.of("10"));
        Map<UUID, CatalogProduct> catalog = Map.of(keyboard.id(), keyboard);

        List<OrderItem> items = OrderMapper.toItems(List.of(new OrderItemRequest(keyboard.id(), 2)), catalog);
        assertThat(items.getFirst().productId()).isEqualTo(keyboard.id());
        assertThat(items.getFirst().productName()).isEqualTo("Teclado");
        assertThat(items.getFirst().subtotal()).isEqualTo(Money.of("20"));

        assertThatThrownBy(() -> OrderMapper.toItems(List.of(new OrderItemRequest(keyboard.id(), 0)), catalog))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Un producto que no está en el catálogo → ProductNotAvailableException (422)")
    void unknownProduct() {
        UUID unknown = UUID.randomUUID();

        assertThatThrownBy(() -> OrderMapper.toItems(List.of(new OrderItemRequest(unknown, 1)), Map.of()))
                .isInstanceOf(ProductNotAvailableException.class)
                .hasMessageContaining(unknown.toString());
    }
}
