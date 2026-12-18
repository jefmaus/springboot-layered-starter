package com.example.app.orders.service;

import com.example.app.orders.api.OrderCancelled;
import com.example.app.orders.api.OrderConfirmed;
import com.example.app.orders.config.OrderProperties;
import com.example.app.orders.dto.CreateOrderRequest;
import com.example.app.orders.dto.OrderItemRequest;
import com.example.app.orders.dto.OrderResponse;
import com.example.app.orders.dto.OrderSummaryResponse;
import com.example.app.orders.exception.OrderNotFoundException;
import com.example.app.orders.mapper.OrderMapper;
import com.example.app.orders.model.Order;
import com.example.app.orders.model.OrderId;
import com.example.app.orders.repository.OrderRepository;
import com.example.app.products.api.CatalogProduct;
import com.example.app.products.api.ProductCatalog;
import com.example.app.shared.exception.ConcurrentUpdateException;
import com.example.app.shared.exception.ForbiddenException;
import com.example.app.shared.model.Role;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.security.AuthenticatedUser;
import com.example.app.shared.security.CurrentUser;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Capa: service.
 *
 * Una clase, sin interfaz. Solo hay una forma de gestionar órdenes, así que una
 * interfaz OrderService con una única OrderServiceImpl solo duplicaría las firmas.
 * El controller la inyecta igual (OrderService), Mockito la simula igual en los tests y
 * Spring le pone el proxy de @Transactional heredando de la clase. Si algún día hubiera
 * dos formas de hacerlo, se extrae la interfaz entonces.
 *
 * Recibe y devuelve DTOs: el controller nunca ve el model ni la entity.
 *
 * No sabe qué base de datos hay detrás. OrderRepository es una interfaz que habla en
 * Order: este service no ve OrderEntity, ni Spring Data, ni JPA. Cambiar de base
 * de datos es cambiar la implementación de esa interfaz, no esta clase.
 *
 * ORQUESTA, no decide. Cada método sigue los mismos pasos:
 *   1. cargar la orden con el repository;
 *   2. pedirle al model que aplique la regla (order.confirm());
 *   3. guardarla con el repository;
 *   4. publicar un evento si a otras funcionalidades les interesa (OrderConfirmed);
 *   5. devolver un DTO.
 *
 * Aquí no hay ningún if (status == ...): esa decisión es del model. Si este service
 * empezara a decidir qué estados se pueden cambiar, el model se quedaría con datos y sin
 * comportamiento (el "modelo anémico").
 *
 * Otras funcionalidades:
 *   - Síncrono, para preguntar: el nombre y el precio de cada línea salen de
 *     ProductCatalog, la API pública de products. Nunca del JSON del cliente.
 *   - Asíncrono, para avisar: confirmar o cancelar publica un evento
 *     (orders.api). Esta clase no sabe quién lo escucha (hoy, notifications, que
 *     envía un email). Spring Modulith guarda el evento en la misma transacción que la orden y lo
 *     entrega después del commit: si la orden no se guarda, no hay aviso, y si el aviso
 *     falla, la orden sigue confirmada y el evento se reintenta (ADR 0007).
 *
 * Quién puede hacer qué, en dos niveles:
 *   1. Por rol, antes de entrar: el @PreAuthorize de cada ruta en OrderController y, en esta
 *      clase, el de expirePendingOrders, que llama una tarea y no pasa por HTTP (ADR 0016).
 *      Si no se cumple, responde 403 sin ejecutar nada.
 *   2. Por recurso, aquí, dentro del método, porque hace falta la orden cargada: ADMIN y
 *      CONSULTANT ven todas; quien solo es CUSTOMER, únicamente las suyas.
 *
 *   Operación            ADMIN        CONSULTANT   CUSTOMER
 *   crear                sí           no           sí (a su nombre)
 *   consultar y listar   todas        todas        las suyas
 *   cancelar             cualquiera   no           las suyas
 *   confirmar            sí           no           no
 *
 * Caducar las pendientes solo lo hace la aplicación (OrderExpirationJob, como system).
 *
 * Una orden ajena que el usuario no puede ver responde 404, no 403: un 403 confirmaría que
 * ese id existe.
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final ProductCatalog productCatalog;
    private final CurrentUser currentUser;
    private final ApplicationEventPublisher events;
    private final OrderProperties.Expiration expiration;
    private final TransactionTemplate transaction;

    /** Inyección por constructor: las dependencias son obligatorias y se ven en la firma. */
    public OrderService(
            OrderRepository orderRepository,
            ProductCatalog productCatalog,
            CurrentUser currentUser,
            ApplicationEventPublisher events,
            OrderProperties properties,
            PlatformTransactionManager transactionManager) {
        this.orderRepository = orderRepository;
        this.productCatalog = productCatalog;
        this.currentUser = currentUser;
        this.events = events;
        this.expiration = properties.expiration();
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * Crea una orden a nombre del usuario autenticado: el cliente sale del token, no del JSON, y el
     * nombre y el precio de cada línea, del catálogo.
     *
     * Lanza ProductNotAvailableException si una línea pide un producto que no se vende
     * Lanza BusinessException si se rompe una regla de creación
     */
    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request) {
        UUID customerId = currentUser.get().id();
        List<UUID> productIds =
                request.items().stream().map(OrderItemRequest::productId).toList();
        Map<UUID, CatalogProduct> products = productCatalog.findAvailable(productIds);
        Order order = Order.create(customerId, OrderMapper.toItems(request.items(), products), now());
        orderRepository.save(order);
        return OrderMapper.toResponse(order);
    }

    /** Lanza OrderNotFoundException si no existe, o si es ajena y el usuario solo ve las suyas */
    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID id) {
        return OrderMapper.toResponse(loadVisible(id, currentUser.get()));
    }

    /**
     * Camino de solo lectura: una página de resúmenes. No reconstruye ningún Order; el
     * repository lee solo las columnas del listado y aquí se convierten en DTO.
     *
     * Quien solo ve sus órdenes recibe siempre las suyas: el filtro customerId se fija con
     * su id, pida lo que pida la URL.
     *
     * status: filtro por estado (null = todos)
     * customerId: filtro por cliente (null = todos)
     * Lanza InvalidRequestException si el estado o el campo de orden no son válidos
     * Lanza ForbiddenException si quien solo ve sus órdenes pide las de otro cliente
     */
    @Transactional(readOnly = true)
    public PageResult<OrderSummaryResponse> findOrders(String status, UUID customerId, PageQuery page) {
        AuthenticatedUser user = currentUser.get();
        UUID filterCustomer = customerId;
        if (!canSeeAllOrders(user)) {
            if (customerId != null && !customerId.equals(user.id())) {
                throw new ForbiddenException("Solo puedes consultar tus propias órdenes");
            }
            filterCustomer = user.id();
        }
        return orderRepository
                .findSummaries(OrderMapper.toSummaryFilter(status, filterCustomer), page)
                .map(OrderMapper::toSummaryResponse);
    }

    /**
     * Solo ADMIN: es la decisión del negocio de aceptar la orden. Publica OrderConfirmed.
     *
     * Lanza OrderNotFoundException si no existe
     * Lanza InvalidOrderStateException si no está PENDING
     * Lanza ConcurrentUpdateException si otra petición la cambió a la vez
     */
    @Transactional
    public OrderResponse confirmOrder(UUID id) {
        Order order = load(id); // 1. cargar
        order.confirm(); // 2. la regla la aplica el model
        orderRepository.save(order); // 3. guardar
        // 4. avisar: el evento se guarda en esta transacción y se entrega después del commit
        events.publishEvent(new OrderConfirmed(order.id().value(), order.customerId(), order.total(), now()));
        return OrderMapper.toResponse(order); // 5. responder con un DTO
    }

    /**
     * ADMIN cancela cualquiera; CUSTOMER, solo las suyas. Publica OrderCancelled.
     *
     * Lanza OrderNotFoundException si no existe, o si es ajena y no la puede ver
     * Lanza ForbiddenException si la puede ver (es también CONSULTANT) pero no es suya
     * Lanza InvalidOrderStateException si ya está cancelada
     * Lanza ConcurrentUpdateException si otra petición la cambió a la vez
     */
    @Transactional
    public OrderResponse cancelOrder(UUID id) {
        AuthenticatedUser user = currentUser.get();
        Order order = loadVisible(id, user);
        if (!user.hasRole(Role.ADMIN) && !order.isOwnedBy(user.id())) {
            throw new ForbiddenException("Solo puedes cancelar tus propias órdenes");
        }
        order.cancel();
        orderRepository.save(order);
        events.publishEvent(
                new OrderCancelled(order.id().value(), order.customerId(), OrderCancelled.Reason.REQUESTED, now()));
        return OrderMapper.toResponse(order);
    }

    /**
     * Cancela las órdenes que llevan PENDING más de app.orders.expiration.pending-ttl, como
     * mucho batch-size por llamada. Lo llama OrderExpirationJob como la aplicación
     * (RunAs.system, que es ADMIN).
     *
     * Cada orden va en su propia transacción (TransactionTemplate): si una falla, las
     * demás siguen caducadas. Si otra petición la confirmó mientras tanto, el model no la toca
     * (expireIfOverdue devuelve false) o el bloqueo optimista lo detecta; en los dos
     * casos se salta.
     *
     * Devuelve cuántas órdenes se cancelaron
     */
    @PreAuthorize("hasRole('ADMIN')")
    public int expirePendingOrders() {
        Instant now = now();
        Duration ttl = expiration.pendingTtl();
        List<OrderId> candidates = transaction.execute(
                status -> orderRepository.findPendingCreatedBefore(now.minus(ttl), expiration.batchSize()));
        int expired = 0;
        for (OrderId id : candidates) {
            try {
                if (Boolean.TRUE.equals(transaction.execute(status -> expire(id, now, ttl)))) {
                    expired++;
                }
            } catch (ConcurrentUpdateException e) {
                log.info("La orden {} cambió mientras caducaba: se deja como está", id);
            }
        }
        return expired;
    }

    /** Dentro de la transacción de una orden: el model decide si caduca. */
    private boolean expire(OrderId id, Instant now, Duration ttl) {
        Order order = load(id.value());
        boolean expired = order.expireIfOverdue(now, ttl);
        if (expired) {
            orderRepository.save(order);
            events.publishEvent(
                    new OrderCancelled(order.id().value(), order.customerId(), OrderCancelled.Reason.EXPIRED, now));
        }
        return expired;
    }

    private Order load(UUID id) {
        return orderRepository.findById(new OrderId(id)).orElseThrow(() -> new OrderNotFoundException(id));
    }

    /** La orden, si el usuario la puede ver. Si no, 404: lo mismo que si no existiera. */
    private Order loadVisible(UUID id, AuthenticatedUser user) {
        Order order = load(id);
        if (!canSeeAllOrders(user) && !order.isOwnedBy(user.id())) {
            throw new OrderNotFoundException(id);
        }
        return order;
    }

    /** ADMIN y CONSULTANT ven todas las órdenes; quien solo es CUSTOMER, las suyas. */
    private static boolean canSeeAllOrders(AuthenticatedUser user) {
        return user.hasAnyRole(Role.ADMIN, Role.CONSULTANT);
    }

    /** Microsegundos: es la precisión que guarda la base de datos. Así el POST y el GET devuelven la misma fecha. */
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
