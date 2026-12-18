package com.example.app.orders.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.app.orders.api.OrderCancelled;
import com.example.app.orders.api.OrderConfirmed;
import com.example.app.orders.config.OrderProperties;
import com.example.app.orders.dto.CreateOrderRequest;
import com.example.app.orders.dto.OrderItemRequest;
import com.example.app.orders.dto.OrderResponse;
import com.example.app.orders.dto.OrderSummaryResponse;
import com.example.app.orders.exception.InvalidOrderStateException;
import com.example.app.orders.exception.OrderNotFoundException;
import com.example.app.orders.exception.ProductNotAvailableException;
import com.example.app.orders.model.Order;
import com.example.app.orders.model.OrderId;
import com.example.app.orders.model.OrderItem;
import com.example.app.orders.model.OrderStatus;
import com.example.app.orders.model.OrderSummary;
import com.example.app.orders.model.OrderSummaryFilter;
import com.example.app.orders.repository.OrderRepository;
import com.example.app.products.api.CatalogProduct;
import com.example.app.products.api.ProductCatalog;
import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.exception.ConcurrentUpdateException;
import com.example.app.shared.exception.ForbiddenException;
import com.example.app.shared.exception.InvalidRequestException;
import com.example.app.shared.model.Money;
import com.example.app.shared.model.Role;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.security.AuthenticatedUser;
import com.example.app.shared.security.CurrentUser;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Test unitario del service: sin Spring y sin base de datos. El repository, el catálogo, el
 * publicador de eventos y el gestor de transacciones son mocks. Comprueba que el service ORQUESTA
 * bien (carga, delega en el model, guarda y publica el evento); las reglas en sí ya las prueba
 * OrderTest. Que el evento se entregue después del commit es cosa de Spring Modulith y lo prueba
 * OrderNotificationIntegrationTest.
 *
 * Quién hace la petición es otro mock (CurrentUser): así se prueban las reglas por
 * recurso (cada CUSTOMER con lo suyo) sin Spring Security. Las reglas por rol
 * (@PreAuthorize) necesitan Spring y las prueba OrderSecurityIntegrationTest.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT) // no todos los tests preguntan por el usuario
class OrderServiceTest {

    private static final UUID ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant CREATED = Instant.parse("2026-01-01T10:00:00Z");
    private static final Duration TTL = Duration.ofHours(48);

    private static final CatalogProduct KEYBOARD =
            new CatalogProduct(UUID.randomUUID(), "SKU-KEYBOARD", "Teclado", Money.of("10.00"));
    private static final CatalogProduct MONITOR =
            new CatalogProduct(UUID.randomUUID(), "SKU-MONITOR", "Monitor", Money.of("150.50"));

    /** El dueño de las órdenes de este test. */
    private static final AuthenticatedUser OWNER = user(Role.CUSTOMER);

    private static final AuthenticatedUser OTHER_CUSTOMER = user(Role.CUSTOMER);
    private static final AuthenticatedUser ADMIN = user(Role.ADMIN);
    private static final AuthenticatedUser CONSULTANT = user(Role.CONSULTANT);
    private static final AuthenticatedUser CONSULTANT_AND_CUSTOMER = user(Role.CONSULTANT, Role.CUSTOMER);

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductCatalog productCatalog;

    @Mock
    private ApplicationEventPublisher events;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private CurrentUser currentUser;

    private OrderService service;

    @Captor
    private ArgumentCaptor<Order> saved;

    @BeforeEach
    void setUp() {
        OrderProperties properties =
                new OrderProperties(new OrderProperties.Expiration(TTL, Duration.ofMinutes(15), 50));
        service =
                new OrderService(orderRepository, productCatalog, currentUser, events, properties, transactionManager);
        given(currentUser.get()).willReturn(OWNER);
    }

    private static AuthenticatedUser user(Role... roles) {
        return new AuthenticatedUser(UUID.randomUUID(), "test|" + UUID.randomUUID(), Set.of(roles));
    }

    /** Una orden como la devolvería el repository al leerla. */
    private static Order stored(String status) {
        return stored(ID, status, CREATED);
    }

    private static Order stored(UUID id, String status, Instant createdAt) {
        return Order.restore(
                new OrderId(id),
                OWNER.id(),
                List.of(new OrderItem(UUID.randomUUID(), "Teclado", 2, Money.of("10.00"))),
                OrderStatus.valueOf(status),
                createdAt,
                0L);
    }

    // ───────────────────────────── crear ─────────────────────────────

    @Test
    @DisplayName("createOrder: nombre y precio del catálogo, a nombre del usuario autenticado, PENDING")
    void createsOrder() {
        given(productCatalog.findAvailable(List.of(KEYBOARD.id(), MONITOR.id())))
                .willReturn(Map.of(KEYBOARD.id(), KEYBOARD, MONITOR.id(), MONITOR));
        CreateOrderRequest request = new CreateOrderRequest(
                List.of(new OrderItemRequest(KEYBOARD.id(), 2), new OrderItemRequest(MONITOR.id(), 1)));

        OrderResponse response = service.createOrder(request);

        verify(orderRepository).save(saved.capture());
        Order order = saved.getValue();
        assertThat(order.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.customerId()).isEqualTo(OWNER.id());
        assertThat(order.items())
                .extracting(OrderItem::productId, OrderItem::productName, OrderItem::unitPrice)
                .containsExactly(
                        tuple(KEYBOARD.id(), "Teclado", Money.of("10.00")),
                        tuple(MONITOR.id(), "Monitor", Money.of("150.50")));
        assertThat(response.id()).isEqualTo(order.id().toString());
        assertThat(response.total()).isEqualByComparingTo("170.50");
        verifyNoInteractions(events); // crear no le interesa a nadie todavía
    }

    @Test
    @DisplayName("createOrder: un producto que el catálogo no da (no existe o retirado) → 422 y nada se guarda")
    void unavailableProduct() {
        UUID missing = UUID.randomUUID();
        given(productCatalog.findAvailable(any())).willReturn(Map.of(KEYBOARD.id(), KEYBOARD));
        CreateOrderRequest request = new CreateOrderRequest(
                List.of(new OrderItemRequest(KEYBOARD.id(), 1), new OrderItemRequest(missing, 1)));

        assertThatThrownBy(() -> service.createOrder(request))
                .isInstanceOf(ProductNotAvailableException.class)
                .satisfies(ex -> assertThat(((ProductNotAvailableException) ex).properties())
                        .containsEntry("productId", missing));
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("createOrder: si el model rechaza la orden, no se guarda nada")
    void rejectedOrderIsNotSaved() {
        CreateOrderRequest empty = new CreateOrderRequest(List.of());

        assertThatThrownBy(() -> service.createOrder(empty))
                .isInstanceOf(BusinessException.class)
                .hasMessage("La orden debe tener al menos una línea");
        verifyNoInteractions(orderRepository, events);
    }

    // ───────────────────────────── consultar y listar ─────────────────────────────

    @Test
    @DisplayName("getOrder: si el repository no la encuentra → OrderNotFoundException")
    void notFound() {
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.getOrder(ID))
                .isInstanceOf(OrderNotFoundException.class)
                .hasMessageContaining(ID.toString());
    }

    @Test
    @DisplayName("findOrders: arma el filtro, pide la página al repository y la convierte en DTO")
    void listsOrderSummaries() {
        given(currentUser.get()).willReturn(ADMIN);
        PageQuery page = PageQuery.of(1, 2);
        UUID customer = OTHER_CUSTOMER.id();
        OrderSummary summary =
                new OrderSummary(new OrderId(ID), customer, OrderStatus.PENDING, Money.of("20.00"), 1, CREATED);
        given(orderRepository.findSummaries(any(), any())).willReturn(PageResult.of(List.of(summary), page, 3));

        PageResult<OrderSummaryResponse> result = service.findOrders("pending", customer, page);

        verify(orderRepository).findSummaries(new OrderSummaryFilter(OrderStatus.PENDING, customer), page);
        assertThat(result.content())
                .extracting(OrderSummaryResponse::id, OrderSummaryResponse::status, OrderSummaryResponse::total)
                .containsExactly(tuple(ID.toString(), "PENDING", new BigDecimal("20.00")));
        assertThat(result.totalElements()).isEqualTo(3);
        assertThat(result.totalPages()).isEqualTo(2);
    }

    @Test
    @DisplayName("findOrders: un estado desconocido → InvalidRequestException (400) sin consultar nada")
    void unknownStatusFilter() {
        assertThatThrownBy(() -> service.findOrders("SHIPPED", null, PageQuery.of(0, 20)))
                .isInstanceOf(InvalidRequestException.class)
                .satisfies(ex -> assertThat(((InvalidRequestException) ex).properties())
                        .containsEntry(
                                "errors", Map.of("status", "valores permitidos: PENDING, CONFIRMED, CANCELLED")));
        verifyNoInteractions(orderRepository);
    }

    @Test
    @DisplayName("findOrders: sin filtros, el filtro va vacío (para quien ve todas)")
    void noFilters() {
        given(currentUser.get()).willReturn(CONSULTANT);
        PageQuery page = PageQuery.of(0, 20);
        given(orderRepository.findSummaries(any(), any())).willReturn(PageResult.of(List.of(), page, 0));

        service.findOrders(null, null, page);

        verify(orderRepository).findSummaries(OrderSummaryFilter.none(), page);
    }

    // ───────────────────────────── cada uno con lo suyo ─────────────────────────────

    @Test
    @DisplayName("findOrders: a un CUSTOMER se le fuerza el filtro con su propio id")
    void customerAlwaysSeesOwnOrders() {
        PageQuery page = PageQuery.of(0, 20);
        given(orderRepository.findSummaries(any(), any())).willReturn(PageResult.of(List.of(), page, 0));

        service.findOrders(null, null, page);
        service.findOrders(null, OWNER.id(), page);

        verify(orderRepository, times(2)).findSummaries(new OrderSummaryFilter(null, OWNER.id()), page);
    }

    @Test
    @DisplayName("findOrders: un CUSTOMER que pide las órdenes de otro → ForbiddenException, sin consultar nada")
    void customerCannotListOthers() {
        assertThatThrownBy(() -> service.findOrders(null, OTHER_CUSTOMER.id(), PageQuery.of(0, 20)))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Solo puedes consultar tus propias órdenes");
        verifyNoInteractions(orderRepository);
    }

    @Test
    @DisplayName("getOrder: la orden de otro cliente → 404, como si no existiera")
    void otherCustomersOrderIsNotFound() {
        given(currentUser.get()).willReturn(OTHER_CUSTOMER);
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.of(stored("PENDING")));

        assertThatThrownBy(() -> service.getOrder(ID)).isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    @DisplayName("getOrder: ADMIN y CONSULTANT ven órdenes de cualquiera; el dueño, la suya")
    void whoSeesAnOrder() {
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.of(stored("PENDING")));

        for (AuthenticatedUser user : List.of(ADMIN, CONSULTANT, OWNER)) {
            given(currentUser.get()).willReturn(user);
            assertThat(service.getOrder(ID).id()).isEqualTo(ID.toString());
        }
    }

    @Test
    @DisplayName("cancelOrder: un CUSTOMER no cancela la orden de otro (404): nada se guarda ni se publica")
    void customerCannotCancelOthers() {
        given(currentUser.get()).willReturn(OTHER_CUSTOMER);
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.of(stored("PENDING")));

        assertThatThrownBy(() -> service.cancelOrder(ID)).isInstanceOf(OrderNotFoundException.class);
        verify(orderRepository, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    @DisplayName("cancelOrder: quien la ve por ser CONSULTANT pero no es su dueño → ForbiddenException")
    void consultantCustomerCannotCancelOthers() {
        given(currentUser.get()).willReturn(CONSULTANT_AND_CUSTOMER);
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.of(stored("PENDING")));

        assertThatThrownBy(() -> service.cancelOrder(ID))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Solo puedes cancelar tus propias órdenes");
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("cancelOrder: ADMIN cancela la orden de cualquiera")
    void adminCancelsAnyOrder() {
        given(currentUser.get()).willReturn(ADMIN);
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.of(stored("PENDING")));

        assertThat(service.cancelOrder(ID).status()).isEqualTo("CANCELLED");
    }

    // ───────────────────────────── confirmar y cancelar: eventos ─────────────────────────────

    @Test
    @DisplayName("confirmOrder: guarda CONFIRMED y DESPUÉS publica OrderConfirmed con lo que necesita quien escucha")
    void confirms() {
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.of(stored("PENDING")));

        OrderResponse response = service.confirmOrder(ID);

        assertThat(response.status()).isEqualTo("CONFIRMED");
        ArgumentCaptor<OrderConfirmed> event = ArgumentCaptor.forClass(OrderConfirmed.class);
        InOrder order = inOrder(orderRepository, events);
        order.verify(orderRepository).save(saved.capture());
        order.verify(events).publishEvent(event.capture());
        assertThat(saved.getValue().status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(event.getValue().orderId()).isEqualTo(ID);
        assertThat(event.getValue().customerId()).isEqualTo(OWNER.id());
        assertThat(event.getValue().total()).isEqualTo(Money.of("20.00"));
        assertThat(event.getValue().confirmedAt()).isNotNull();
    }

    @Test
    @DisplayName("confirmOrder sobre una cancelada: el model la rechaza; no se guarda ni se publica nada")
    void cannotConfirmCancelled() {
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.of(stored("CANCELLED")));

        assertThatThrownBy(() -> service.confirmOrder(ID)).isInstanceOf(InvalidOrderStateException.class);
        verify(orderRepository, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    @DisplayName("confirmOrder: si el guardado choca (@Version), no se publica el evento")
    void noEventWhenSaveFails() {
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.of(stored("PENDING")));
        willThrow(new ConcurrentUpdateException("order", ID, null))
                .given(orderRepository)
                .save(any());

        assertThatThrownBy(() -> service.confirmOrder(ID)).isInstanceOf(ConcurrentUpdateException.class);
        verifyNoInteractions(events);
    }

    @Test
    @DisplayName("cancelOrder: CONFIRMED → CANCELLED y publica OrderCancelled (REQUESTED)")
    void cancels() {
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.of(stored("CONFIRMED")));

        OrderResponse response = service.cancelOrder(ID);

        assertThat(response.status()).isEqualTo("CANCELLED");
        InOrder order = inOrder(orderRepository, events);
        order.verify(orderRepository).save(saved.capture());
        order.verify(events)
                .publishEvent(argThat((Object e) -> e instanceof OrderCancelled cancelled
                        && cancelled.orderId().equals(ID)
                        && cancelled.reason() == OrderCancelled.Reason.REQUESTED));
        assertThat(saved.getValue().status()).isEqualTo(OrderStatus.CANCELLED);
    }

    // ───────────────────────────── caducar ─────────────────────────────

    @Test
    @DisplayName(
            "expirePendingOrders: busca las PENDING más viejas que el TTL y cancela solo las que el model da por vencidas")
    void expiresOverdueOrders() {
        Instant threeDaysAgo = Instant.now().minus(3, ChronoUnit.DAYS);
        UUID overdue = UUID.randomUUID();
        UUID confirmedMeanwhile = UUID.randomUUID();
        given(orderRepository.findPendingCreatedBefore(any(), anyInt()))
                .willReturn(List.of(new OrderId(overdue), new OrderId(confirmedMeanwhile)));
        given(orderRepository.findById(new OrderId(overdue)))
                .willReturn(Optional.of(stored(overdue, "PENDING", threeDaysAgo)));
        given(orderRepository.findById(new OrderId(confirmedMeanwhile)))
                .willReturn(Optional.of(stored(confirmedMeanwhile, "CONFIRMED", threeDaysAgo)));

        int expired = service.expirePendingOrders();

        assertThat(expired).isEqualTo(1);
        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(orderRepository).findPendingCreatedBefore(cutoff.capture(), eq(50));
        assertThat(cutoff.getValue())
                .isBetween(
                        Instant.now().minus(TTL).minusSeconds(5), Instant.now().minus(TTL));
        verify(orderRepository).save(saved.capture());
        assertThat(saved.getValue().id().value()).isEqualTo(overdue);
        assertThat(saved.getValue().status()).isEqualTo(OrderStatus.CANCELLED);
        verify(events)
                .publishEvent(argThat((Object e) -> e instanceof OrderCancelled cancelled
                        && cancelled.orderId().equals(overdue)
                        && cancelled.reason() == OrderCancelled.Reason.EXPIRED));
    }

    @Test
    @DisplayName(
            "expirePendingOrders: una orden que choca al guardar se salta y las demás siguen; cada una en su transacción")
    void conflictSkipsOnlyThatOrder() {
        Instant threeDaysAgo = Instant.now().minus(3, ChronoUnit.DAYS);
        UUID conflicting = UUID.randomUUID();
        UUID fine = UUID.randomUUID();
        given(orderRepository.findPendingCreatedBefore(any(), anyInt()))
                .willReturn(List.of(new OrderId(conflicting), new OrderId(fine)));
        given(orderRepository.findById(new OrderId(conflicting)))
                .willReturn(Optional.of(stored(conflicting, "PENDING", threeDaysAgo)));
        given(orderRepository.findById(new OrderId(fine)))
                .willReturn(Optional.of(stored(fine, "PENDING", threeDaysAgo)));
        willThrow(new ConcurrentUpdateException("order", conflicting, null))
                .given(orderRepository)
                .save(argThat(o -> o.id().value().equals(conflicting)));

        assertThat(service.expirePendingOrders()).isEqualTo(1);
        verify(transactionManager).rollback(any());
        verify(transactionManager, times(2)).commit(any()); // la búsqueda y la orden que sí caducó
        verify(events)
                .publishEvent(argThat((Object e) -> e instanceof OrderCancelled cancelled
                        && cancelled.orderId().equals(fine)));
    }
}
