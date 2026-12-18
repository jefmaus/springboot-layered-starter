package com.example.app.orders.repository.jpa;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Capa: repository (implementación JPA). Una fila de la proyección del listado, tal cual la devuelve
 * la consulta de SpringDataOrderRepository.findSummaries: tipos de columna, sin tipos del model.
 *
 * Es pública solo porque Hibernate la instancia desde el JPQL (select new ...); fuera de
 * este paquete no se usa. JpaOrderRepository la convierte en model.OrderSummary.
 */
public record OrderSummaryRow(
        UUID id, UUID customerId, String status, BigDecimal totalAmount, Integer itemCount, Instant createdAt) {}
