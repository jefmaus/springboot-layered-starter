package com.example.app.orders.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Capa: dto. El JSON que llega en POST /api/orders.
 *
 * No trae el cliente: la orden es siempre del usuario autenticado, que el service saca del
 * token. Si el cliente viajara en el JSON, cualquiera podría crear órdenes a nombre de otro.
 *
 * Las anotaciones solo comprueban el FORMATO: que cada campo venga. Si falta uno, el
 * controller responde 400 y el service ni se entera.
 *
 * Las reglas de NEGOCIO (al menos una línea, cantidad mayor que cero, precio positivo) no se
 * repiten aquí: las comprueba el model y el error es un 422. Una regla, un solo sitio.
 */
public record CreateOrderRequest(
        @NotNull(message = "es obligatorio") List<@Valid OrderItemRequest> items) {}
