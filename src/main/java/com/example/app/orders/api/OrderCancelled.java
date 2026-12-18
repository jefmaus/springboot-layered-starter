package com.example.app.orders.api;

import java.time.Instant;
import java.util.UUID;

/**
 * Capa: api (evento público de orders, Java puro). Una orden pasó a CANCELLED.
 *
 * Mismas garantías y el mismo cuidado de contrato que OrderConfirmed.
 *
 * customerId: el id del usuario dueño de la orden
 * reason: por qué se canceló: lo pidió alguien, o caducó sin confirmarse
 */
public record OrderCancelled(UUID orderId, UUID customerId, Reason reason, Instant cancelledAt) {

    public enum Reason {
        /** La canceló su dueño o un ADMIN (POST /api/orders/{id}/cancel). */
        REQUESTED,
        /** Estuvo PENDING más tiempo del permitido (app.orders.expiration.pending-ttl). */
        EXPIRED
    }
}
