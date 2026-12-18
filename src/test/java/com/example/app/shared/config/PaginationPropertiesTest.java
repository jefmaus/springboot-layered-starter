package com.example.app.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * Las propiedades se validan al arrancar: un valor inválido impide que la aplicación arranque, con un
 * mensaje que dice qué propiedad está mal. Mejor que descubrirlo en producción con la primera petición.
 */
class PaginationPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(PaginationProperties.class)
    static class Config {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class);

    @Test
    @DisplayName("Valores válidos → se leen en el record")
    void bindsValidValues() {
        runner.withPropertyValues("app.pagination.default-size=25", "app.pagination.max-size=200")
                .run(context -> assertThat(context.getBean(PaginationProperties.class))
                        .isEqualTo(new PaginationProperties(25, 200)));
    }

    @Test
    @DisplayName("max-size = 0 → la aplicación no arranca")
    void rejectsZeroMaxSize() {
        runner.withPropertyValues("app.pagination.default-size=20", "app.pagination.max-size=0")
                .run(context ->
                        assertThat(context).hasFailed().getFailure().rootCause().hasMessageContaining("maxSize"));
    }

    @Test
    @DisplayName("default-size mayor que max-size → la aplicación no arranca")
    void rejectsDefaultAboveMax() {
        runner.withPropertyValues("app.pagination.default-size=50", "app.pagination.max-size=10")
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("default-size no puede ser mayor que max-size"));
    }
}
