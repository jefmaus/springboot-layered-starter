package com.example.app.orders.repository.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.orders.entity.OrderEntity;
import com.example.app.orders.entity.OrderItemEmbeddable;
import com.example.app.shared.repository.jpa.JpaAuditingConfig;
import com.example.app.support.PostgresTestcontainer;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.jdbc.Sql;

/**
 * Test de la interfaz de Spring Data contra una base de datos real (PostgreSQL). Solo se levanta JPA:
 * ni controller ni service. Comprueba lo que hace Spring Data, no reglas de negocio.
 */
@DataJpaTest
@Sql(statements = {"delete from order_items", "delete from orders"})
@Import({JpaAuditingConfig.class, PostgresTestcontainer.class})
@WithMockUser("test-repository") // la auditoría (created_by, updated_by) necesita a alguien
class SpringDataOrderRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");
    private static final UUID CUSTOMER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID KEYBOARD = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID MONITOR = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Autowired
    private SpringDataOrderRepository repository;

    @Autowired
    private EntityManager entityManager;

    /** Una fila nueva (sin versión): save() hace INSERT. */
    private static OrderEntity row(UUID id, String status, Instant createdAt) {
        return row(id, status, createdAt, null);
    }

    /** Una fila que ya existe, con la versión que se leyó: save() hace UPDATE ... WHERE version = ?. */
    private static OrderEntity row(UUID id, String status, Instant createdAt, Long version) {
        return new OrderEntity(
                id,
                CUSTOMER,
                status,
                new BigDecimal("170.50"),
                createdAt,
                List.of(
                        new OrderItemEmbeddable(KEYBOARD, "Teclado", 2, new BigDecimal("10.00")),
                        new OrderItemEmbeddable(MONITOR, "Monitor", 1, new BigDecimal("150.50"))),
                version);
    }

    @Test
    @DisplayName("Guarda la orden con sus líneas y la lee igual")
    void savesAndReads() {
        UUID id = UUID.randomUUID();
        repository.save(row(id, "PENDING", T0));
        flushAndClear();

        OrderEntity read = repository.findById(id).orElseThrow();
        assertThat(read.getStatus()).isEqualTo("PENDING");
        assertThat(read.getItems())
                .extracting(OrderItemEmbeddable::getProductId)
                .containsExactly(KEYBOARD, MONITOR);
        assertThat(read.getItems().get(1).getUnitPrice()).isEqualByComparingTo("150.50");
    }

    @Test
    @DisplayName("save() con un id que ya existe actualiza la fila: no la duplica")
    void saveWithSameIdUpdates() {
        UUID id = UUID.randomUUID();
        repository.save(row(id, "PENDING", T0));
        flushAndClear();

        Long readVersion = repository.findById(id).orElseThrow().getVersion();
        repository.save(row(id, "CONFIRMED", T0, readVersion));
        flushAndClear();

        assertThat(repository.count()).isEqualTo(1);
        assertThat(repository.findById(id))
                .get()
                .extracting(OrderEntity::getStatus)
                .isEqualTo("CONFIRMED");
        assertThat(repository.findById(id).orElseThrow().getItems()).hasSize(2);
    }

    @Test
    @DisplayName("@Version: la fila nace con versión 0 y cada UPDATE la sube en 1")
    void versionGrowsOnEachUpdate() {
        UUID id = UUID.randomUUID();
        repository.save(row(id, "PENDING", T0));
        flushAndClear();
        assertThat(repository.findById(id).orElseThrow().getVersion()).isZero();

        repository.save(row(id, "CONFIRMED", T0, 0L));
        flushAndClear();
        assertThat(repository.findById(id).orElseThrow().getVersion()).isEqualTo(1L);
    }

    @Test
    @DisplayName("@Version: guardar con una versión vieja falla en vez de pisar el cambio de otro")
    void staleVersionIsRejected() {
        UUID id = UUID.randomUUID();
        repository.save(row(id, "PENDING", T0));
        flushAndClear();

        // Alguien leyó la versión 0 y confirmó: la fila ya está en la versión 1.
        repository.save(row(id, "CONFIRMED", T0, 0L));
        flushAndClear();

        // Otro también había leído la versión 0 e intenta cancelar con ese dato viejo.
        assertThatThrownBy(() -> repository.saveAndFlush(row(id, "CANCELLED", T0, 0L)))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    @DisplayName("findSummaries: la proyección lee el total guardado, cuenta las líneas y aplica el orden")
    void projectionQuery() {
        UUID newer = UUID.randomUUID();
        UUID older = UUID.randomUUID();
        repository.save(row(newer, "PENDING", T0.plusSeconds(60)));
        repository.save(row(older, "CONFIRMED", T0));
        flushAndClear();

        Page<OrderSummaryRow> page = repository.findSummaries(
                null, null, PageRequest.of(0, 10, Sort.by("createdAt").ascending()));

        assertThat(page.getContent())
                .containsExactly(
                        new OrderSummaryRow(older, CUSTOMER, "CONFIRMED", new BigDecimal("170.50"), 2, T0),
                        new OrderSummaryRow(
                                newer, CUSTOMER, "PENDING", new BigDecimal("170.50"), 2, T0.plusSeconds(60)));
    }

    @Test
    @DisplayName("findSummaries: el filtro también se aplica al countQuery (totalElements correcto)")
    void projectionCountRespectsFilter() {
        repository.save(row(UUID.randomUUID(), "PENDING", T0));
        repository.save(row(UUID.randomUUID(), "PENDING", T0.plusSeconds(1)));
        repository.save(row(UUID.randomUUID(), "CONFIRMED", T0.plusSeconds(2)));
        flushAndClear();

        Page<OrderSummaryRow> page = repository.findSummaries("PENDING", CUSTOMER, PageRequest.of(0, 1));

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
