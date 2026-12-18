package com.example.app.orders.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Capa: dto. El JSON que devuelve la API.
 *
 * Es el contrato con los clientes de la API. Por eso no se devuelve la entity: renombrar una
 * columna o añadir un campo interno a la tabla no debe cambiar el JSON que reciben.
 */
public record OrderResponse(
        String id,
        String customerId,
        String status,
        List<OrderItemResponse> items,
        BigDecimal total,
        Instant createdAt) {}
