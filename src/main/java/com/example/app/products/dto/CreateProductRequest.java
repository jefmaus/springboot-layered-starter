package com.example.app.products.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Capa: dto. El JSON de POST /api/products.
 *
 * Aquí solo el formato (400). Que el precio sea positivo es una regla de negocio y la comprueba
 * Product (422).
 */
public record CreateProductRequest(
        @NotNull(message = "es obligatorio")
        @Pattern(regexp = "[A-Za-z0-9-]{1,50}", message = "de 1 a 50 letras, números o guiones")
        String sku,

        @NotBlank(message = "es obligatorio") @Size(max = 200, message = "máximo 200 caracteres")
        String name,

        @NotNull(message = "es obligatorio") BigDecimal price) {}
