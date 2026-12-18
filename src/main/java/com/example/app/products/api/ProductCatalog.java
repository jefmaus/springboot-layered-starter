package com.example.app.products.api;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Capa: api. Lo único de products que otra funcionalidad puede usar de forma síncrona
 * (ADR 0007).
 *
 * orders lo usa para tomar el nombre y el precio de cada línea del catálogo, no del JSON
 * del cliente: si el precio viajara en la petición, cualquiera podría comprar a 0,01.
 *
 * Lo implementa products.service.ProductCatalogService. Quien lo usa depende solo de este
 * paquete, nunca del service, del model ni del repository de products.
 */
public interface ProductCatalog {

    /**
     * Los productos que se pueden pedir ahora (existen y están activos), por id. Un id que no existe
     * o un producto inactivo no aparece en el mapa.
     */
    Map<UUID, CatalogProduct> findAvailable(Collection<UUID> productIds);

    /** El producto activo con ese SKU (sin distinguir mayúsculas). */
    Optional<CatalogProduct> findAvailableBySku(String sku);
}
