package com.example.app.orders.repository.jpa;

import com.example.app.orders.model.Order;
import com.example.app.orders.model.OrderId;
import com.example.app.orders.model.OrderStatus;
import com.example.app.orders.model.OrderSummary;
import com.example.app.orders.model.OrderSummaryFilter;
import com.example.app.orders.repository.OrderRepository;
import com.example.app.shared.exception.ConcurrentUpdateException;
import com.example.app.shared.model.Money;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.pagination.SortOrder;
import com.example.app.shared.repository.jpa.JpaPaging;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

/**
 * Capa: repository (implementación JPA de OrderRepository).
 *
 * Traduce el contrato, que habla de Order, a Spring Data JPA, que habla de
 * OrderEntity: convierte con OrderEntityMapper y delega en
 * SpringDataOrderRepository. No tiene reglas de negocio ni abre transacciones: la
 * transacción la abre el service y esta clase trabaja dentro de ella.
 *
 * Todo lo que es JPA queda en este paquete (y en entity). Para cambiar de base de
 * datos se reemplaza este paquete por otro que implemente OrderRepository.
 */
@Repository
public class JpaOrderRepository implements OrderRepository {

    /**
     * Nombre en el API → propiedad de OrderEntity. Solo se puede ordenar por estos campos;
     * cualquier otro responde 400. El API dice total aunque la propiedad se llame
     * totalAmount: renombrar la entity no rompe a los clientes.
     */
    private static final Map<String, String> SORTABLE_FIELDS = Map.of(
            "createdAt", "createdAt",
            "status", "status",
            "customerId", "customerId",
            "total", "totalAmount");

    /** Sin sort: la más nueva primero. */
    private static final List<SortOrder> DEFAULT_SORT = List.of(SortOrder.desc("createdAt"));

    private final SpringDataOrderRepository jpa;

    public JpaOrderRepository(SpringDataOrderRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Order> findById(OrderId id) {
        return jpa.findById(id.value()).map(OrderEntityMapper::toModel);
    }

    @Override
    public PageResult<OrderSummary> findSummaries(OrderSummaryFilter filter, PageQuery page) {
        Pageable pageable = JpaPaging.toPageable(page, SORTABLE_FIELDS, DEFAULT_SORT);
        String status = filter.status() == null ? null : filter.status().name();
        return JpaPaging.toPageResult(
                jpa.findSummaries(status, filter.customerId(), pageable), page, JpaOrderRepository::toSummary);
    }

    @Override
    public List<OrderId> findPendingCreatedBefore(Instant cutoff, int limit) {
        return jpa.findIdsByStatusCreatedBefore(OrderStatus.PENDING.name(), cutoff, Limit.of(limit)).stream()
                .map(OrderId::new)
                .toList();
    }

    private static OrderSummary toSummary(OrderSummaryRow row) {
        return new OrderSummary(
                new OrderId(row.id()),
                row.customerId(),
                OrderStatus.valueOf(row.status()),
                Money.of(row.totalAmount()),
                row.itemCount(),
                row.createdAt());
    }

    @Override
    public void save(Order order) {
        try {
            // saveAndFlush: JPA solo encola el cambio; el UPDATE ... WHERE version = ? se ejecuta en el
            // flush. Sin él, el choque saltaría al hacer commit, fuera de este try/catch.
            jpa.saveAndFlush(OrderEntityMapper.toEntity(order));
        } catch (OptimisticLockingFailureException ex) {
            // La excepción de Spring no sale de este paquete: arriba solo se conoce la propia.
            throw new ConcurrentUpdateException("order", order.id().value(), ex);
        }
    }
}
