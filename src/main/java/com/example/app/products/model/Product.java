package com.example.app.products.model;

import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.model.Money;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

/**
 * Capa: model (Java puro). Un producto del catálogo.
 *
 * El catálogo es la fuente del precio: una orden copia el nombre y el precio del producto en el
 * momento de crearse (orders los pide con products.api.ProductCatalog), así que
 * cambiar el precio aquí no altera las órdenes que ya existen.
 *
 * Un producto no se borra: se desactiva. Las órdenes antiguas lo siguen nombrando y un producto
 * inactivo no se puede pedir (isAvailable()).
 */
public class Product {

    private final ProductId id;
    private final String sku;
    private String name;
    private Money price;
    private boolean active;
    private final Instant createdAt;

    /** Versión para el bloqueo optimista. El model la transporta sin usarla. */
    private final Long version;

    private Product(
            ProductId id, String sku, String name, Money price, boolean active, Instant createdAt, Long version) {
        this.id = Objects.requireNonNull(id, "id");
        this.sku = Objects.requireNonNull(sku, "sku");
        this.name = Objects.requireNonNull(name, "name");
        this.price = Objects.requireNonNull(price, "price");
        this.active = active;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.version = version;
    }

    /**
     * Un producto nuevo, activo. El SKU se guarda en mayúsculas: sku-1 y SKU-1 son el
     * mismo producto.
     *
     * Lanza BusinessException si falta el SKU o el nombre, o el precio no es positivo
     */
    public static Product create(String sku, String name, Money price, Instant createdAt) {
        if (sku == null || sku.isBlank()) {
            throw new BusinessException("El producto debe tener un SKU");
        }
        return new Product(
                ProductId.newId(),
                sku.trim().toUpperCase(Locale.ROOT),
                checkedName(name),
                checkedPrice(price),
                true,
                createdAt,
                null);
    }

    /** Reconstruye un producto guardado, sin volver a validar. Solo lo usa el mapper de persistencia. */
    public static Product restore(
            ProductId id, String sku, String name, Money price, boolean active, Instant createdAt, Long version) {
        return new Product(id, sku, name, price, active, createdAt, version);
    }

    // ───────────────────────────── reglas de negocio ─────────────────────────────

    /**
     * Cambia los datos editables. El SKU no cambia: es la clave con la que otros sistemas
     * (inventario, facturación) conocen el producto.
     *
     * Lanza BusinessException si falta el nombre o el precio no es positivo
     */
    public void update(String name, Money price, boolean active) {
        this.name = checkedName(name);
        this.price = checkedPrice(price);
        this.active = active;
    }

    /** Se puede pedir en una orden nueva. */
    public boolean isAvailable() {
        return active;
    }

    private static String checkedName(String name) {
        if (name == null || name.isBlank()) {
            throw new BusinessException("El producto debe tener un nombre");
        }
        return name.trim();
    }

    private static Money checkedPrice(Money price) {
        if (price == null || !price.isPositive()) {
            throw new BusinessException("El precio del producto debe ser mayor que cero");
        }
        return price;
    }

    // ───────────────────────────── lectura (sin setters) ─────────────────────────────

    public ProductId id() {
        return id;
    }

    public String sku() {
        return sku;
    }

    public String name() {
        return name;
    }

    public Money price() {
        return price;
    }

    public boolean isActive() {
        return active;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Long version() {
        return version;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Product other && id.equals(other.id));
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "Product[id=%s, sku=%s, price=%s, active=%s]".formatted(id, sku, price, active);
    }
}
