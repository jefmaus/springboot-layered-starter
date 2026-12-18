package com.example.app.orders.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** La tabla completa de cambios de estado: 3 × 3 = 9 casos. */
class OrderStatusTest {

    @ParameterizedTest(name = "{0} → {1}: {2}")
    @CsvSource({
        "PENDING,   PENDING,   false",
        "PENDING,   CONFIRMED, true",
        "PENDING,   CANCELLED, true",
        "CONFIRMED, PENDING,   false",
        "CONFIRMED, CONFIRMED, false",
        "CONFIRMED, CANCELLED, true",
        "CANCELLED, PENDING,   false",
        "CANCELLED, CONFIRMED, false",
        "CANCELLED, CANCELLED, false"
    })
    void transitions(OrderStatus from, OrderStatus to, boolean allowed) {
        assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
    }
}
