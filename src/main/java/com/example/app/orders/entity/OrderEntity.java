package com.example.app.orders.entity;

import com.example.app.shared.entity.AuditedEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Capa: entity. Es la tabla orders.
 *
 * Refleja la base de datos y nada más: columnas, tipos y relaciones. No tiene reglas de
 * negocio; esas viven en model.Order. Tiene constructor vacío porque JPA lo exige para
 * crear el objeto al leer una fila.
 *
 * Solo la usa la implementación JPA del repository (repository.jpa). El service no la
 * ve: trabaja con model.Order. Nunca sale como JSON: el controller devuelve
 * OrderResponse. Es un detalle de JPA: con otra base de datos, esta clase se reemplaza.
 *
 * El estado se guarda como texto ("PENDING") para que la tabla no dependa del orden de
 * las constantes del enum.
 *
 * Las columnas de auditoría (created_by, updated_by, updated_at) vienen
 * de AuditedEntity y las llena Spring Data al guardar.
 */
@Entity
@Table(name = "orders")
public class OrderEntity extends AuditedEntity {

    @Id
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(nullable = false, length = 20)
    private String status;

    /**
     * Copia del total que calculó Order.total() al guardar. No es una regla: el model
     * lo sigue calculando y al leer la orden se ignora esta columna.
     *
     * Existe para el camino de solo lectura: el listado (OrderSummary) lee el total con una
     * consulta sin cargar las líneas y sin repetir en SQL la fórmula del total. Nunca queda
     * desactualizado porque las líneas de una orden no cambian después de crearla. Si algún día
     * cambiaran, el mapper vuelve a copiar el total en cada guardado.
     */
    @Column(name = "total_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /**
     * Control de concurrencia (bloqueo optimista). El número de veces que se ha modificado la fila.
     *
     * El problema que evita: dos peticiones leen la misma orden PENDING a la vez; una la
     * confirma y la otra la cancela. Sin versión, la que guarda última pisa a la otra sin enterarse
     * ("actualización perdida") y el cliente recibe dos avisos contradictorios.
     *
     * Con @Version, Hibernate escribe cada UPDATE así:
     *   UPDATE orders SET status = ?, version = 1 WHERE id = ? AND version = 0
     *
     * Solo actualiza si la versión sigue siendo la que se leyó. Si otra petición ya la cambió,
     * el UPDATE no encuentra la fila, Hibernate lanza una excepción, la transacción hace rollback y
     * GlobalExceptionHandler responde 409. Nadie bloquea la fila mientras lee: el choque
     * solo se detecta al guardar (por eso se llama "optimista").
     *
     * Long y no long: null significa "orden nueva, aún sin fila". Así
     * Spring Data sabe que debe hacer INSERT; con un valor hace UPDATE comprobando la versión.
     * Este campo no lo toca nadie a mano: lo pone y lo incrementa Hibernate.
     */
    @Version
    private Long version;

    /** Las líneas no tienen id propio: se guardan en la tabla order_items junto a su orden. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "order_items", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_number")
    private List<OrderItemEmbeddable> items = new ArrayList<>();

    /** Lo usa JPA al leer una fila. */
    protected OrderEntity() {}

    /**
     * version es null en una orden nueva (aún no existe la fila). En una que ya existe
     * debe ser la que se leyó de la base de datos: es la que Hibernate pondrá en el
     * WHERE version = ? para detectar si alguien la cambió entretanto.
     */
    public OrderEntity(
            UUID id,
            UUID customerId,
            String status,
            BigDecimal totalAmount,
            Instant createdAt,
            List<OrderItemEmbeddable> items,
            Long version) {
        this.id = id;
        this.version = version;
        this.customerId = customerId;
        this.status = status;
        this.totalAmount = totalAmount;
        this.createdAt = createdAt;
        this.items = new ArrayList<>(items);
    }

    public UUID getId() {
        return id;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public String getStatus() {
        return status;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<OrderItemEmbeddable> getItems() {
        return items;
    }

    public Long getVersion() {
        return version;
    }
}
