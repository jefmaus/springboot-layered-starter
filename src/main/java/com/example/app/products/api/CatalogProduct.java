package com.example.app.products.api;

import com.example.app.shared.model.Money;
import java.util.UUID;

/**
 * Capa: api (la API pública de products, Java puro). Lo que otra funcionalidad necesita
 * saber de un producto que se puede vender.
 *
 * Es una copia de solo lectura, no el model: si Product cambia por dentro, este record
 * no cambia y nadie fuera de products se entera.
 */
public record CatalogProduct(UUID id, String sku, String name, Money price) {}
