package com.example.app.orders.model;

import com.example.app.orders.exception.InvalidOrderStateException;
import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.model.Money;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Capa: model (Java puro).
 *
 * La orden de verdad: la que sabe qué se puede y qué no se puede hacer con ella. No es una entity
 * de JPA, ni tiene setters ni constructor vacío. La tabla es OrderEntity, en el paquete entity, y
 * OrderEntityMapper (en repository.jpa) copia los datos de una a otra.
 *
 * ¿Por qué no poner estos métodos en OrderEntity? Porque JPA necesita en la entity un
 * constructor vacío y campos que pueda rellenar, y con ellos cualquiera puede dejar la orden en un
 * estado inválido saltándose las reglas. Aquí la única forma de cambiar el estado es
 * confirm() o cancel().
 *
 * Dos formas de obtener una orden:
 *   - create: una orden nueva. Comprueba las reglas de creación.
 *   - restore: una orden que ya existía, leída de la base de datos por el mapper.
 */
public class Order {

    private final OrderId id;
    private final UUID customerId;
    private final List<OrderItem> items;
    private final Instant createdAt;
    private OrderStatus status;

    /**
     * La versión de la fila que se leyó (null si la orden es nueva). El model no la usa para
     * ninguna regla: solo la guarda para devolvérsela intacta a la base de datos al guardar.
     *
     * ¿Por qué tiene que pasar por aquí? Porque el service lee la fila, la convierte en
     * Order, aplica la regla y la vuelve a convertir en fila. Si la versión se perdiera en
     * ese viaje, Hibernate no sabría qué versión se leyó y no podría detectar que otra petición
     * cambió la orden mientras tanto. Ver OrderEntity.version.
     */
    private final Long version;

    private Order(
            OrderId id, UUID customerId, List<OrderItem> items, OrderStatus status, Instant createdAt, Long version) {
        this.id = Objects.requireNonNull(id, "id");
        this.version = version;
        this.customerId = customerId;
        this.items = List.copyOf(items);
        this.status = Objects.requireNonNull(status, "status");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    /**
     * Crea una orden nueva: necesita cliente y al menos una línea, y nace en OrderStatus.PENDING.
     * La fecha la recibe del service: así los tests pueden fijarla.
     */
    public static Order create(UUID customerId, List<OrderItem> items, Instant createdAt) {
        if (customerId == null) {
            throw new BusinessException("La orden debe tener un cliente");
        }
        if (items == null || items.isEmpty()) {
            throw new BusinessException("La orden debe tener al menos una línea");
        }
        return new Order(OrderId.newId(), customerId, items, OrderStatus.PENDING, createdAt, null);
    }

    /**
     * Reconstruye una orden guardada. No repite las reglas de creación: ya las pasó al crearse.
     * version es la de la fila leída; se devuelve tal cual al guardar.
     */
    public static Order restore(
            OrderId id, UUID customerId, List<OrderItem> items, OrderStatus status, Instant createdAt, Long version) {
        return new Order(id, customerId, items, status, createdAt, version);
    }

    // ───────────────────────────── reglas de negocio ─────────────────────────────

    /** Solo se confirma una orden PENDING. */
    public void confirm() {
        changeStatusTo(OrderStatus.CONFIRMED);
    }

    /** Se cancela una orden PENDING o CONFIRMED. Una cancelada no se vuelve a cancelar. */
    public void cancel() {
        changeStatusTo(OrderStatus.CANCELLED);
    }

    /**
     * Cancela la orden si lleva PENDING más de pendingTtl: nadie la confirmó a tiempo.
     *
     * Devuelve si la canceló, en lugar de lanzar una excepción, porque no caducar es un resultado
     * normal: entre la búsqueda de candidatas y este momento, la orden pudo confirmarse.
     *
     * Devuelve true si estaba vencida y quedó CANCELLED; false si no se tocó
     */
    public boolean expireIfOverdue(Instant now, Duration pendingTtl) {
        if (status != OrderStatus.PENDING || createdAt.plus(pendingTtl).isAfter(now)) {
            return false;
        }
        changeStatusTo(OrderStatus.CANCELLED);
        return true;
    }

    /** ¿Es una orden de este cliente? La usa el service para que un CUSTOMER solo trabaje con las suyas. */
    public boolean isOwnedBy(UUID customerId) {
        return this.customerId.equals(customerId);
    }

    /** El total se calcula aquí y en ningún otro sitio. */
    public Money total() {
        return items.stream().map(OrderItem::subtotal).reduce(Money.ZERO, Money::add);
    }

    private void changeStatusTo(OrderStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new InvalidOrderStateException(id.value(), status.name(), target.name());
        }
        status = target;
    }

    // ───────────────────────────── lectura (sin setters) ─────────────────────────────

    public OrderId id() {
        return id;
    }

    public UUID customerId() {
        return customerId;
    }

    /** Lista inmutable: nadie añade líneas desde fuera. */
    public List<OrderItem> items() {
        return items;
    }

    public OrderStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    /** La versión leída de la base de datos; null en una orden nueva. */
    public Long version() {
        return version;
    }

    /** Dos órdenes son la misma si tienen el mismo id, aunque cambien sus datos. */
    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Order other && id.equals(other.id));
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "Order[id=%s, customer=%s, status=%s, total=%s]".formatted(id, customerId, status, total());
    }
}
