package com.example.app.shared.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.shared.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    @DisplayName("10 y 10.00 son el mismo dinero")
    void equalByValue() {
        assertThat(Money.of("10")).isEqualTo(Money.of("10.00"));
    }

    @Test
    @DisplayName("Sumar y multiplicar devuelven un Money nuevo")
    void arithmeticIsImmutable() {
        Money ten = Money.of("10");

        assertThat(ten.add(Money.of("0.50"))).isEqualTo(Money.of("10.50"));
        assertThat(ten.multiply(3)).isEqualTo(Money.of("30"));
        assertThat(ten).isEqualTo(Money.of("10"));
    }

    @Test
    @DisplayName("No existe el dinero negativo")
    void cannotBeNegative() {
        assertThatThrownBy(() -> Money.of("-1"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("negativo");
    }

    @Test
    @DisplayName("Redondea a dos decimales (redondeo bancario)")
    void roundsToCents() {
        assertThat(Money.of("2.345").amount()).isEqualByComparingTo("2.34");
        assertThat(Money.of("2.355").amount()).isEqualByComparingTo("2.36");
    }
}
