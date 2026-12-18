package com.example.app.shared.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Capa: config. Paginación de los listados (app.pagination.*).
 *
 * defaultSize se usa cuando la petición no trae size. maxSize es el
 * límite: pedir más devuelve 400. Sin límite, un cliente podría pedir un millón de filas de una vez.
 */
@Validated
@ConfigurationProperties("app.pagination")
public record PaginationProperties(
        @Min(1) int defaultSize, @Min(1) @Max(1000) int maxSize) {

    @AssertTrue(message = "default-size no puede ser mayor que max-size")
    boolean isDefaultSizeWithinMax() {
        return defaultSize <= maxSize;
    }
}
