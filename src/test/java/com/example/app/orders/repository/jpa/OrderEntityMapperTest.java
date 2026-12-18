package com.example.app.orders.repository.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.app.orders.entity.OrderEntity;
import com.example.app.orders.model.Order;
import com.example.app.orders.model.OrderItem;
import com.example.app.shared.model.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La conversión fila ⇄ model solo copia: lo que entra por un lado sale igual por el otro. */
class OrderEntityMapperTest {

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
    @DisplayName("model → entity → model no pierde nada")
    void roundTrip() {
        Order order = confirmedOrder();

        Order back = OrderEntityMapper.toModel(OrderEntityMapper.toEntity(order));

        assertThat(back).isEqualTo(order);
        assertThat(back.customerId()).isEqualTo(order.customerId());
        assertThat(back.status()).isEqualTo(order.status());
        assertThat(back.items()).containsExactlyElementsOf(order.items());
        assertThat(back.createdAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("La versión leída de la fila viaja por el model y vuelve a la entity sin cambiar")
    void versionTravelsUntouched() {
        OrderEntity row = OrderEntityMapper.toEntity(confirmedOrder());
        OrderEntity read = new OrderEntity(
                row.getId(),
                row.getCustomerId(),
                row.getStatus(),
                row.getTotalAmount(),
                row.getCreatedAt(),
                row.getItems(),
                7L); // como si la base de datos dijera "versión 7"

        Order order = OrderEntityMapper.toModel(read);
        order.cancel();
        OrderEntity toSave = OrderEntityMapper.toEntity(order);

        // Si aquí llegara otra versión (o null), Hibernate no podría detectar un cambio concurrente.
        assertThat(toSave.getVersion()).isEqualTo(7L);
        assertThat(OrderEntityMapper.toEntity(confirmedOrder()).getVersion())
                .as("una orden nueva no tiene versión")
                .isNull();
    }

    @Test
    @DisplayName("La entity guarda el estado como texto y el precio como BigDecimal")
    void entityStoresPlainValues() {
        OrderEntity entity = OrderEntityMapper.toEntity(confirmedOrder());

        assertThat(entity.getStatus()).isEqualTo("CONFIRMED");
        assertThat(entity.getItems()).hasSize(2);
        assertThat(entity.getItems().getFirst().getUnitPrice()).isEqualByComparingTo("10.00");
    }

    @Test
    @DisplayName("La entity guarda una copia del total que calculó el model (para el camino de solo lectura)")
    void entityStoresTotalComputedByModel() {
        Order order = confirmedOrder();

        assertThat(OrderEntityMapper.toEntity(order).getTotalAmount())
                .isEqualByComparingTo(order.total().amount())
                .isEqualByComparingTo("170.50");
    }

    @Test
    @DisplayName("Al leer, el total lo vuelve a calcular el model: la columna no manda")
    void modelIgnoresStoredTotal() {
        OrderEntity row = OrderEntityMapper.toEntity(confirmedOrder());
        OrderEntity tampered = new OrderEntity(
                row.getId(),
                row.getCustomerId(),
                row.getStatus(),
                new BigDecimal("1.00"),
                row.getCreatedAt(),
                row.getItems(),
                0L);

        assertThat(OrderEntityMapper.toModel(tampered).total()).isEqualTo(Money.of("170.50"));
    }
}
