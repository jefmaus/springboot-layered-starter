package com.example.app.orders.model;

import java.util.UUID;

/**
 * Capa: model (Java puro). Filtros del listado de órdenes; un campo null no filtra.
 *
 * customerId limita el listado a las órdenes de un cliente. Para un usuario que solo es
 * CUSTOMER lo fija el service con su propio id, sin importar lo que pida la URL.
 */
public record OrderSummaryFilter(OrderStatus status, UUID customerId) {

    /** Sin filtros: todas las órdenes. */
    public static OrderSummaryFilter none() {
        return new OrderSummaryFilter(null, null);
    }
}
