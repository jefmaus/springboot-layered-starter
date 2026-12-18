package com.example.app.orders.mapper;

import com.example.app.orders.dto.OrderItemRequest;
import com.example.app.orders.dto.OrderItemResponse;
import com.example.app.orders.dto.OrderResponse;
import com.example.app.orders.dto.OrderSummaryResponse;
import com.example.app.orders.exception.ProductNotAvailableException;
import com.example.app.orders.model.Order;
import com.example.app.orders.model.OrderItem;
import com.example.app.orders.model.OrderStatus;
import com.example.app.orders.model.OrderSummary;
import com.example.app.orders.model.OrderSummaryFilter;
import com.example.app.products.api.CatalogProduct;
import com.example.app.shared.exception.InvalidRequestException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Capa: mapper. Traduce entre los DTO del API y el model (incluidas sus vistas de solo lectura, *Summary).
 *
 *   CreateOrderRequest ──toItems()───────────▶ List<OrderItem>       (dto       → model)
 *   Order              ──toResponse()────────▶ OrderResponse         (model     → dto)
 *   OrderSummary       ──toSummaryResponse()─▶ OrderSummaryResponse  (model     → dto)
 *   ?status&customerId ──toSummaryFilter()───▶ OrderSummaryFilter    (url       → model)
 *
 * No conoce la entity: la conversión fila ⇄ model es asunto de la base de datos y vive con
 * ella, en repository.jpa.OrderEntityMapper. Así, cambiar de base de datos no toca este
 * mapper.
 *
 * Solo copia datos: no decide nada. Construir un OrderItem sí puede lanzar una
 * BusinessException, pero esa regla la comprueba el model, no el mapper.
 *
 * Se escribe a mano para que se vea qué hace. En un proyecto grande lo genera MapStruct.
 */
public final class OrderMapper {

    private OrderMapper() {}

    /**
     * Cada línea de la petición, con el nombre y el precio que dice el catálogo en este momento. La
     * orden guarda esa copia: si el precio cambia mañana, esta orden no cambia.
     *
     * products: los productos disponibles, por id (ProductCatalog.findAvailable)
     * Lanza ProductNotAvailableException si una línea pide un producto que no está en el mapa
     */
    public static List<OrderItem> toItems(List<OrderItemRequest> items, Map<UUID, CatalogProduct> products) {
        return items.stream()
                .map(item -> {
                    CatalogProduct product = products.get(item.productId());
                    if (product == null) {
                        throw new ProductNotAvailableException(item.productId());
                    }
                    return new OrderItem(product.id(), product.name(), item.quantity(), product.price());
                })
                .toList();
    }

    public static OrderResponse toResponse(Order order) {
        return new OrderResponse(
                order.id().toString(),
                order.customerId().toString(),
                order.status().name(),
                order.items().stream()
                        .map(item -> new OrderItemResponse(
                                item.productId().toString(),
                                item.productName(),
                                item.quantity(),
                                item.unitPrice().amount(),
                                item.subtotal().amount()))
                        .toList(),
                order.total().amount(),
                order.createdAt());
    }

    public static OrderSummaryResponse toSummaryResponse(OrderSummary summary) {
        return new OrderSummaryResponse(
                summary.id().toString(),
                summary.customerId().toString(),
                summary.status().name(),
                summary.total().amount(),
                summary.itemCount(),
                summary.createdAt());
    }

    /**
     * Arma el filtro del listado desde los parámetros de la URL. null o vacío = sin filtro.
     *
     * Lanza InvalidRequestException si status no es un estado conocido (400, no 500)
     */
    public static OrderSummaryFilter toSummaryFilter(String status, UUID customerId) {
        return new OrderSummaryFilter(toStatus(status), customerId);
    }

    private static OrderStatus toStatus(String status) {
        if (isBlank(status)) {
            return null;
        }
        try {
            return OrderStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            String allowed = Arrays.stream(OrderStatus.values()).map(Enum::name).collect(Collectors.joining(", "));
            throw new InvalidRequestException("status", "valores permitidos: " + allowed);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
