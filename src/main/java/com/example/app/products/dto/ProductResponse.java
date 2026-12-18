package com.example.app.products.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Capa: dto. Un producto en las respuestas JSON. */
public record ProductResponse(
        String id, String sku, String name, BigDecimal price, boolean active, Instant createdAt) {}
