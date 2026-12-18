package com.example.app.orders.model;

import com.example.app.shared.model.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * Capa: model (Java puro), vista de solo lectura. Una fila del listado de órdenes: lo que se muestra, nada más.
 *
 * El camino de solo lectura. Para mostrar una lista no hace falta reconstruir cada
 * Order con sus líneas ni pasar por sus reglas: el repository lee solo estas columnas con
 * una consulta a medida y el service las convierte en DTO. Las escrituras (crear, confirmar,
 * cancelar) siguen pasando siempre por el model.
 *
 * Usa los tipos del model (OrderId, OrderStatus, Money) para no perder su
 * significado, pero no tiene comportamiento: es un record sin reglas.
 */
public record OrderSummary(
        OrderId id, UUID customerId, OrderStatus status, Money total, int itemCount, Instant createdAt) {}
