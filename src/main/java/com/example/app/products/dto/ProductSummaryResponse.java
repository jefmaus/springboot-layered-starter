package com.example.app.products.dto;

import java.math.BigDecimal;

/** Capa: dto. Una fila de GET /api/products. */
public record ProductSummaryResponse(String id, String sku, String name, BigDecimal price, boolean active) {}
