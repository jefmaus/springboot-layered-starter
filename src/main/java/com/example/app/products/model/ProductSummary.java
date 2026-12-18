package com.example.app.products.model;

import com.example.app.shared.model.Money;

/** Capa: model, vista de solo lectura. Una fila del listado de productos (ADR 0002 y 0017). */
public record ProductSummary(ProductId id, String sku, String name, Money price, boolean active) {}
