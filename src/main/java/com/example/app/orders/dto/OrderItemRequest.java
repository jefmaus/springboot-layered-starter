package com.example.app.orders.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Capa: dto. Cada línea del JSON de entrada: qué producto y cuántos.
 *
 * No trae nombre ni precio: los pone el catálogo (products.api.ProductCatalog). Si el
 * precio viajara en el JSON, el cliente decidiría cuánto paga.
 *
 * Integer y no int: con int, un campo que falta llegaría como 0
 * y no se podría distinguir de un cero escrito a propósito.
 */
public record OrderItemRequest(
        @NotNull(message = "es obligatorio") UUID productId,
        @NotNull(message = "es obligatorio") Integer quantity) {}
