package com.example.app.orders.repository.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.orders.model.Order;
import com.example.app.orders.model.OrderId;
import com.example.app.orders.model.OrderItem;
import com.example.app.orders.model.OrderStatus;
import com.example.app.orders.model.OrderSummary;
import com.example.app.orders.model.OrderSummaryFilter;
import com.example.app.orders.repository.OrderRepository;
import com.example.app.shared.exception.ConcurrentUpdateException;
import com.example.app.shared.exception.InvalidRequestException;
import com.example.app.shared.model.Money;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.pagination.SortOrder;
import com.example.app.shared.repository.jpa.JpaAuditingConfig;
import com.example.app.support.PostgresTestcontainer;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.jdbc.Sql;

/**
 * La implementación JPA cumple el contrato OrderRepository contra PostgreSQL: guarda un
 * Order y lo devuelve igual. Si mañana se escribe otra implementación (Mongo, JDBC...),
 * necesita un test como este.
 */
@DataJpaTest
@Sql(statements = {"delete from order_items", "delete from orders"})
@Import({JpaOrderRepository.class, JpaAuditingConfig.class, PostgresTestcontainer.class})
@WithMockUser("test-repository") // la auditoría (created_by, updated_by) necesita a alguien
class JpaOrderRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");
    private static final UUID CUSTOMER_1 = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID CUSTOMER_2 = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID CUSTOMER_3 = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Autowired
    private OrderRepository repository;

    @Autowired
    private EntityManager entityManager;

    private static Order newOrder(Instant createdAt) {
        return newOrder(CUSTOMER_1, createdAt);
    }

    private static Order newOrder(UUID customerId, Instant createdAt) {
        return Order.create(
                customerId,
                List.of(
                        new OrderItem(UUID.randomUUID(), "Teclado", 2, Money.of("10.00")),
                        new OrderItem(UUID.randomUUID(), "Monitor", 1, Money.of("150.50"))),
                createdAt);
    }

    @Test
    @DisplayName("Guarda una orden y la devuelve con los mismos datos")
    void savesAndFinds() {
        Order order = newOrder(T0);
        repository.save(order);
        flushAndClear();

        Order read = repository.findById(order.id()).orElseThrow();
        assertThat(read).isEqualTo(order);
        assertThat(read.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(read.items()).containsExactlyElementsOf(order.items());
        assertThat(read.total()).isEqualTo(Money.of("170.50"));
        assertThat(read.version()).as("la versión que puso la base de datos").isZero();
    }

    @Test
    @DisplayName("Guardar una orden leída y cambiada la actualiza")
    void updatesExisting() {
        Order order = newOrder(T0);
        repository.save(order);
        flushAndClear();

        Order read = repository.findById(order.id()).orElseThrow();
        read.confirm();
        repository.save(read);
        flushAndClear();

        assertThat(repository.findById(order.id()).orElseThrow().status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(repository
                        .findSummaries(OrderSummaryFilter.none(), PageQuery.of(0, 10))
                        .totalElements())
                .as("actualiza, no duplica")
                .isEqualTo(1);
    }

    // ───────────────────────────── camino de solo lectura ─────────────────────────────

    @Test
    @DisplayName("findSummaries: el resumen trae el total guardado y cuenta las líneas sin cargarlas")
    void summaryHasStoredTotalAndItemCount() {
        Order order = newOrder(T0);
        repository.save(order);
        flushAndClear();

        PageResult<OrderSummary> page = repository.findSummaries(OrderSummaryFilter.none(), PageQuery.of(0, 10));

        assertThat(page.content())
                .containsExactly(
                        new OrderSummary(order.id(), CUSTOMER_1, OrderStatus.PENDING, Money.of("170.50"), 2, T0));
    }

    @Test
    @DisplayName("findSummaries: por defecto la más nueva primero; pagina y calcula los totales")
    void summariesNewestFirstAndPaged() {
        Order oldest = save(newOrder(CUSTOMER_1, T0));
        Order middle = save(newOrder(CUSTOMER_2, T0.plusSeconds(60)));
        Order newest = save(newOrder(CUSTOMER_3, T0.plusSeconds(120)));

        PageResult<OrderSummary> first = repository.findSummaries(OrderSummaryFilter.none(), PageQuery.of(0, 2));
        PageResult<OrderSummary> second = repository.findSummaries(OrderSummaryFilter.none(), PageQuery.of(1, 2));

        assertThat(first.content()).extracting(OrderSummary::id).containsExactly(newest.id(), middle.id());
        assertThat(second.content()).extracting(OrderSummary::id).containsExactly(oldest.id());
        assertThat(first.totalElements()).isEqualTo(3);
        assertThat(first.totalPages()).isEqualTo(2);
    }

    @Test
    @DisplayName("findSummaries: filtra por estado y por cliente")
    void summariesFiltered() {
        Order pending = save(newOrder(CUSTOMER_1, T0));
        Order confirmed = newOrder(CUSTOMER_1, T0.plusSeconds(60));
        confirmed.confirm();
        save(confirmed);
        save(newOrder(CUSTOMER_2, T0.plusSeconds(120)));

        assertThat(ids(new OrderSummaryFilter(OrderStatus.PENDING, CUSTOMER_1))).containsExactly(pending.id());
        assertThat(ids(new OrderSummaryFilter(null, CUSTOMER_1))).containsExactly(confirmed.id(), pending.id());
        assertThat(ids(new OrderSummaryFilter(OrderStatus.CONFIRMED, null))).containsExactly(confirmed.id());
    }

    @Test
    @DisplayName("findSummaries: ordena por el nombre del API ('total') aunque la propiedad se llame distinto")
    void summariesSortedByApiName() {
        Order cheap =
                save(Order.create(CUSTOMER_1, List.of(new OrderItem(UUID.randomUUID(), "A", 1, Money.of("5.00"))), T0));
        Order expensive = save(Order.create(
                CUSTOMER_1, List.of(new OrderItem(UUID.randomUUID(), "B", 1, Money.of("500.00"))), T0.plusSeconds(1)));

        PageResult<OrderSummary> byTotalAsc =
                repository.findSummaries(OrderSummaryFilter.none(), PageQuery.of(0, 10, SortOrder.asc("total")));

        assertThat(byTotalAsc.content()).extracting(OrderSummary::id).containsExactly(cheap.id(), expensive.id());
    }

    @Test
    @DisplayName("findSummaries: ordenar por un campo que no está en la lista → InvalidRequestException")
    void unknownSortField() {
        PageQuery bySecret = PageQuery.of(0, 10, SortOrder.asc("version"));

        assertThatThrownBy(() -> repository.findSummaries(OrderSummaryFilter.none(), bySecret))
                .isInstanceOf(InvalidRequestException.class)
                .satisfies(
                        ex -> assertThat(((InvalidRequestException) ex).properties())
                                .containsEntry(
                                        "errors",
                                        Map.of(
                                                "sort",
                                                "no se puede ordenar por 'version'; valores permitidos: createdAt, customerId, status, total")));
    }

    private List<OrderId> ids(OrderSummaryFilter filter) {
        return repository.findSummaries(filter, PageQuery.of(0, 10)).content().stream()
                .map(OrderSummary::id)
                .toList();
    }

    private Order save(Order order) {
        repository.save(order);
        flushAndClear();
        return order;
    }

    @Test
    @DisplayName("Guardar con una versión vieja lanza ConcurrentUpdateException, no la de Spring")
    void staleVersionIsTranslated() {
        Order order = newOrder(T0);
        repository.save(order);
        flushAndClear();

        Order first = repository.findById(order.id()).orElseThrow(); // lee v0
        flushAndClear();
        Order second = repository.findById(order.id()).orElseThrow(); // otra petición también lee v0

        first.confirm();
        repository.save(first); // la primera guarda: v1
        flushAndClear();

        second.cancel();
        assertThatThrownBy(() -> repository.save(second)) // la segunda guarda con v0
                .isInstanceOf(ConcurrentUpdateException.class)
                .hasMessageContaining(order.id().value().toString());
    }

    @Test
    @DisplayName(
            "findPendingCreatedBefore: solo PENDING anteriores al corte, de la más vieja a la más nueva, con límite")
    void pendingCreatedBefore() {
        Order oldest = save(newOrder(T0));
        Order older = save(newOrder(T0.plusSeconds(60)));
        save(newOrder(T0.plusSeconds(7_200))); // después del corte
        Order confirmed = newOrder(T0.minusSeconds(60));
        confirmed.confirm();
        save(confirmed);
        Instant cutoff = T0.plusSeconds(3_600);

        assertThat(repository.findPendingCreatedBefore(cutoff, 10)).containsExactly(oldest.id(), older.id());
        assertThat(repository.findPendingCreatedBefore(cutoff, 1)).containsExactly(oldest.id());
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
