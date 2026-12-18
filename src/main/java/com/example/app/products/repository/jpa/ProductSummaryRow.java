package com.example.app.products.repository.jpa;

import java.math.BigDecimal;
import java.util.UUID;

/** Capa: repository.jpa. Una fila de la proyección del listado, con los tipos de las columnas. */
public record ProductSummaryRow(UUID id, String sku, String name, BigDecimal price, boolean active) {}
