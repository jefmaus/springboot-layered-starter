package com.example.app.shared.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

class EventPublicationMetricsTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    private double gauge(String status) {
        return registry.get("app.events.publications")
                .tag("status", status)
                .gauge()
                .value();
    }

    @Test
    @DisplayName("Cuenta los eventos fallidos y los pendientes en cada lectura")
    void countsByStatus() {
        given(jdbc.queryForObject(contains("'FAILED'"), eq(Long.class))).willReturn(3L, 0L);
        given(jdbc.queryForObject(contains("'PROCESSING'"), eq(Long.class))).willReturn(1L);
        new EventPublicationMetrics(jdbc).bindTo(registry);

        assertThat(gauge("failed")).isEqualTo(3);
        assertThat(gauge("pending")).isEqualTo(1);
        assertThat(gauge("failed")).as("se vuelve a consultar en cada lectura").isZero();
    }

    @Test
    @DisplayName("Si la base no responde, la métrica vale NaN en vez de romper la lectura de Prometheus")
    void databaseDown() {
        given(jdbc.queryForObject(contains("'FAILED'"), eq(Long.class)))
                .willThrow(new DataAccessResourceFailureException("sin conexión"));
        new EventPublicationMetrics(jdbc).bindTo(registry);

        assertThat(gauge("failed")).isNaN();
    }
}
