package com.example.app.orders.repository.jpa;

import com.example.app.orders.entity.OrderEntity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Capa: repository (implementación JPA). La interfaz de Spring Data: Spring genera la
 * implementación en tiempo de ejecución.
 *
 * Habla en términos de OrderEntity y de tipos de Spring Data (Page,
 * Pageable), por eso solo la usa JpaOrderRepository. El service nunca la ve.
 */
public interface SpringDataOrderRepository extends JpaRepository<OrderEntity, UUID> {

    /**
     * Camino de solo lectura: una página de resúmenes con una sola consulta a medida.
     *
     *   - Solo lee las columnas que muestra el listado; las líneas no se cargan (size(o.items)
     *     las cuenta en la base de datos).
     *   - El total sale de la columna total_amount, que es una copia de Order.total():
     *     la fórmula no se repite en SQL.
     *   - Un filtro null no filtra.
     *   - El orden y la página los pone Spring Data a partir de pageable. El
     *     countQuery explícito evita que Spring Data tenga que deducirlo de la proyección.
     */
    @Query(value = """
                    select new com.example.app.orders.repository.jpa.OrderSummaryRow(
                        o.id, o.customerId, o.status, o.totalAmount, size(o.items), o.createdAt)
                    from OrderEntity o
                    where (:status is null or o.status = :status)
                      and (:customerId is null or o.customerId = :customerId)
                    """, countQuery = """
                    select count(o) from OrderEntity o
                    where (:status is null or o.status = :status)
                      and (:customerId is null or o.customerId = :customerId)
                    """)
    Page<OrderSummaryRow> findSummaries(String status, UUID customerId, Pageable pageable);

    /** Candidatas a caducar. Usa el índice ix_orders_status_created_at. */
    @Query("select o.id from OrderEntity o where o.status = :status and o.createdAt < :cutoff order by o.createdAt")
    List<UUID> findIdsByStatusCreatedBefore(String status, Instant cutoff, Limit limit);
}
