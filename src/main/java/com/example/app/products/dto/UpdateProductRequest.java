package com.example.app.products.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Capa: dto. El JSON de PUT /api/products/{id}: todos los campos editables (el SKU no lo es).
 * active: false retira el producto del catálogo sin borrarlo.
 */
public record UpdateProductRequest(
        @NotBlank(message = "es obligatorio") @Size(max = 200, message = "máximo 200 caracteres")
        String name,

        @NotNull(message = "es obligatorio") BigDecimal price,
        @NotNull(message = "es obligatorio") Boolean active) {}
