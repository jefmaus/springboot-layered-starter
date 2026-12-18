package com.example.app.orders.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Capa: dto. Un elemento de GET /api/orders: el resumen de una orden, sin sus líneas.
 * El detalle completo está en GET /api/orders/{id} (OrderResponse).
 */
public record OrderSummaryResponse(
        String id, String customerId, String status, BigDecimal total, int itemCount, Instant createdAt) {}
