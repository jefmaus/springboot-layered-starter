package com.example.app.products.entity;

import com.example.app.shared.entity.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Capa: entity. Es la tabla products (migración V3__products_create_tables.sql).
 *
 * Solo la forma de la tabla: las reglas viven en model.Product y esta clase solo la ve
 * repository.jpa. @Version detecta dos ediciones simultáneas del mismo producto.
 */
@Entity
@Table(name = "products")
public class ProductEntity extends AuditedEntity {

    @Id
    private UUID id;

    @Column(nullable = false, length = 50, updatable = false)
    private String sku;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal price;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    private Long version;

    /** Lo usa JPA al leer una fila. */
    protected ProductEntity() {}

    /** version es null en un producto nuevo y la leída de la base en uno existente. */
    public ProductEntity(
            UUID id, String sku, String name, BigDecimal price, boolean active, Instant createdAt, Long version) {
        this.id = id;
        this.sku = sku;
        this.name = name;
        this.price = price;
        this.active = active;
        this.createdAt = createdAt;
        this.version = version;
    }

    public UUID getId() {
        return id;
    }

    public String getSku() {
        return sku;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Long getVersion() {
        return version;
    }
}
