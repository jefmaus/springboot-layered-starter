package com.example.app.orders.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.orders.exception.InvalidOrderStateException;
import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.model.Money;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests del model: JUnit puro, sin Spring, sin base de datos y sin mocks.
 * Si una regla de negocio no se puede probar así, está en la capa equivocada.
 */
class OrderTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final UUID CUSTOMER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final OrderItem KEYBOARD = new OrderItem(UUID.randomUUID(), "Teclado", 2, Money.of("10.00"));
    private static final OrderItem MONITOR = new OrderItem(UUID.randomUUID(), "Monitor", 1, Money.of("150.50"));

    private static Order newOrder() {
        return Order.create(CUSTOMER, List.of(KEYBOARD, MONITOR), NOW);
    }

    @Test
    @DisplayName("Una orden nueva nace PENDING, con id, con la fecha recibida y su total")
    void newOrderIsPending() {
        Order order = newOrder();

        assertThat(order.id()).isNotNull();
        assertThat(order.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.createdAt()).isEqualTo(NOW);
        assertThat(order.total()).isEqualTo(Money.of("170.50"));
    }

    @Test
    @DisplayName("Sin líneas no hay orden")
    void needsAtLeastOneLine() {
        assertThatThrownBy(() -> Order.create(CUSTOMER, List.of(), NOW))
                .isInstanceOf(BusinessException.class)
                .hasMessage("La orden debe tener al menos una línea");
    }

    @Test
    @DisplayName("Sin cliente no hay orden")
    void needsCustomer() {
        assertThatThrownBy(() -> Order.create(null, List.of(KEYBOARD), NOW))
                .isInstanceOf(BusinessException.class)
                .hasMessage("La orden debe tener un cliente");
    }

    @Test
    @DisplayName("PENDING → CONFIRMED")
    void confirmPending() {
        Order order = newOrder();

        order.confirm();

        assertThat(order.status()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    @DisplayName("Confirmar dos veces lanza InvalidOrderStateException con los dos estados")
    void cannotConfirmTwice() {
        Order order = newOrder();
        order.confirm();

        assertThatThrownBy(order::confirm).isInstanceOfSatisfying(InvalidOrderStateException.class, ex -> {
            assertThat(ex.properties())
                    .containsEntry("currentStatus", "CONFIRMED")
                    .containsEntry("targetStatus", "CONFIRMED");
            assertThat(ex).hasMessageContaining(order.id().toString());
        });
    }

    @Test
    @DisplayName("CONFIRMED → CANCELLED")
    void cancelConfirmed() {
        Order order = newOrder();
        order.confirm();

        order.cancel();

        assertThat(order.status()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    @DisplayName("CANCELLED es final: ni confirmar ni volver a cancelar")
    void cancelledIsFinal() {
        Order order = newOrder();
        order.cancel();

        assertThatThrownBy(order::confirm).isInstanceOf(InvalidOrderStateException.class);
        assertThatThrownBy(order::cancel).isInstanceOf(InvalidOrderStateException.class);
    }

    @Test
    @DisplayName("Las líneas no se pueden modificar desde fuera")
    void itemsAreReadOnly() {
        Order order = newOrder();

        assertThatThrownBy(() -> order.items().add(KEYBOARD)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("Dos órdenes son la misma si tienen el mismo id")
    void equalityById() {
        Order order = newOrder();
        Order sameId = Order.restore(order.id(), UUID.randomUUID(), List.of(MONITOR), OrderStatus.CANCELLED, NOW, 3L);
        Order otherId = newOrder();

        assertThat(order).isEqualTo(sameId).hasSameHashCodeAs(sameId);
        assertThat(order).isNotEqualTo(otherId);
    }

    @Test
    @DisplayName("Caduca solo lo PENDING más viejo que el TTL; lo demás no cambia")
    void expireIfOverdue() {
        Duration ttl = Duration.ofHours(48);
        Order fresh = newOrder();
        assertThat(fresh.expireIfOverdue(NOW.plus(ttl).minusSeconds(1), ttl)).isFalse();
        assertThat(fresh.status()).isEqualTo(OrderStatus.PENDING);

        assertThat(fresh.expireIfOverdue(NOW.plus(ttl), ttl)).isTrue();
        assertThat(fresh.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(fresh.expireIfOverdue(NOW.plus(ttl), ttl)).as("ya cancelada").isFalse();

        Order confirmed = newOrder();
        confirmed.confirm();
        assertThat(confirmed.expireIfOverdue(NOW.plus(Duration.ofDays(30)), ttl))
                .isFalse();
        assertThat(confirmed.status()).isEqualTo(OrderStatus.CONFIRMED);
    }
}
