package com.example.app.orders.repository;

import com.example.app.orders.model.Order;
import com.example.app.orders.model.OrderId;
import com.example.app.orders.model.OrderSummary;
import com.example.app.orders.model.OrderSummaryFilter;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Capa: repository. El contrato: qué necesita el service de la base de datos.
 *
 * Es una interfaz de Java puro que habla en términos del model (Order, OrderId y la vista OrderSummary)
 * y de la paginación propia (PageQuery, PageResult). No extiende JpaRepository, no
 * conoce OrderEntity y no importa nada de Spring ni de JPA. El service solo ve esto.
 *
 * La implementación vive aparte, en repository.jpa: JpaOrderRepository la cumple con Spring Data
 * JPA y PostgreSQL. Para cambiar de base de datos (Mongo, JDBC a mano, otra API...) se escribe
 * otra implementación de esta interfaz en su propio paquete y se borra la de JPA. El service, el
 * model, el controller y sus tests no cambian.
 *
 *   OrderService ──usa──▶ OrderRepository (esta interfaz)
 *                                ▲
 *                                │ implementa
 *                         JpaOrderRepository ──usa──▶ SpringDataOrderRepository ──▶ OrderEntity ──▶ PostgreSQL
 */
public interface OrderRepository {

    /** La orden con ese id, o vacío si no existe. */
    Optional<Order> findById(OrderId id);

    /**
     * Camino de solo lectura: una página de resúmenes, sin cargar las líneas ni pasar por el model.
     *
     * Orden por defecto: createdAt descendente (la más nueva primero). Campos por los que
     * se puede ordenar: createdAt, status, customerId y total.
     *
     * Lanza InvalidRequestException si se pide ordenar por otro campo
     */
    PageResult<OrderSummary> findSummaries(OrderSummaryFilter filter, PageQuery page);

    /**
     * Los ids de las órdenes PENDING creadas antes de cutoff, las más antiguas primero. Son
     * candidatas a caducar: la decisión final la toma Order.expireIfOverdue.
     *
     * limit: como mucho cuántas
     */
    List<OrderId> findPendingCreatedBefore(Instant cutoff, int limit);

    /**
     * Guarda la orden: la crea si es nueva y la actualiza si ya existía.
     *
     * Lanza ConcurrentUpdateException si otra petición la
     *   cambió desde que se leyó (cualquier implementación debe detectarlo y avisar con esta
     *   excepción, traduciendo la de su tecnología si hace falta)
     */
    void save(Order order);
}
