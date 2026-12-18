package com.example.app.orders.repository.jpa;

import com.example.app.orders.entity.OrderEntity;
import com.example.app.orders.entity.OrderItemEmbeddable;
import com.example.app.orders.model.Order;
import com.example.app.orders.model.OrderId;
import com.example.app.orders.model.OrderItem;
import com.example.app.orders.model.OrderStatus;
import com.example.app.shared.model.Money;

/**
 * Capa: repository (implementación JPA). Convierte entre la fila y el model.
 *
 *   OrderEntity ──toModel()──▶ Order        (entity → model)
 *   Order       ──toEntity()─▶ OrderEntity  (model  → entity)
 *
 * Vive junto a JpaOrderRepository y no es pública: fuera de este paquete nadie sabe
 * que existe OrderEntity. Las conversiones DTO ⇄ model siguen en mapper.OrderMapper.
 */
final class OrderEntityMapper {

    private OrderEntityMapper() {}

    static Order toModel(OrderEntity entity) {
        return Order.restore(
                new OrderId(entity.getId()),
                entity.getCustomerId(),
                entity.getItems().stream()
                        .map(item -> new OrderItem(
                                item.getProductId(),
                                item.getProductName(),
                                item.getQuantity(),
                                Money.of(item.getUnitPrice())))
                        .toList(),
                OrderStatus.valueOf(entity.getStatus()),
                entity.getCreatedAt(),
                entity.getVersion()); // la versión leída viaja con la orden…
    }

    static OrderEntity toEntity(Order order) {
        return new OrderEntity(
                order.id().value(),
                order.customerId(),
                order.status().name(),
                order.total().amount(), // copia para el camino de solo lectura (ver OrderEntity.totalAmount)
                order.createdAt(),
                order.items().stream()
                        .map(item -> new OrderItemEmbeddable(
                                item.productId(),
                                item.productName(),
                                item.quantity(),
                                item.unitPrice().amount()))
                        .toList(),
                order.version()); // …y vuelve a la fila: Hibernate la usa en el WHERE version = ?
    }
}
