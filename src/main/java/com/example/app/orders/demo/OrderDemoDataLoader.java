package com.example.app.orders.demo;

import com.example.app.orders.dto.CreateOrderRequest;
import com.example.app.orders.dto.OrderItemRequest;
import com.example.app.orders.dto.OrderResponse;
import com.example.app.orders.service.OrderService;
import com.example.app.products.api.CatalogProduct;
import com.example.app.products.api.ProductCatalog;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.security.AuthenticatedUser;
import com.example.app.shared.security.RunAs;
import com.example.app.shared.security.UserAccount;
import com.example.app.shared.security.UserAccountProvider;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Capa: demo.
 *
 * Crea dos órdenes de ejemplo al arrancar, las dos del usuario de prueba customer: una
 * confirmada y otra pendiente. Con su token se ven sus órdenes; con el de consultant, todas.
 *
 * Usa el mismo OrderService que el controller, así que los datos de ejemplo también
 * pasan por las reglas del model y por las de cada recurso: cada orden la crea su cliente
 * (RunAs.user) y la confirma la aplicación (RunAs.system, que es ADMIN). Confirmar
 * publica OrderConfirmed, así que en desarrollo llega un email a customer (Mailpit).
 *
 * No depende de otras funcionalidades: el usuario sale del puerto UserAccountProvider y
 * los productos de la API pública ProductCatalog, por SKU. @Order(2): corre después
 * de TestUsersLoader (que crea a customer) y de ProductDemoDataLoader (que
 * crea los productos). Si falta alguno, no crea nada.
 *
 * Solo se crea con app.orders.demo-data.enabled=true: el perfil dev lo enciende; la
 * configuración base (producción y tests) lo deja apagado.
 *
 * Es idempotente: si el cliente de ejemplo ya tiene órdenes, no hace nada. La base de datos de
 * desarrollo (compose.yaml) conserva los datos entre arranques, y sin esta comprobación cada
 * spring-boot:run sumaría dos órdenes más.
 */
@Component
@Order(2)
@ConditionalOnBooleanProperty("app.orders.demo-data.enabled")
public class OrderDemoDataLoader implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(OrderDemoDataLoader.class);

    /** El usuario de prueba CUSTOMER de TestUsersLoader. */
    private static final String CUSTOMER = "customer";

    private final OrderService orderService;
    private final UserAccountProvider accounts;
    private final ProductCatalog catalog;

    public OrderDemoDataLoader(OrderService orderService, UserAccountProvider accounts, ProductCatalog catalog) {
        this.orderService = orderService;
        this.accounts = accounts;
        this.catalog = catalog;
    }

    @Override
    public void run(String... args) {
        Optional<AuthenticatedUser> found =
                RunAs.system(() -> accounts.findByUsername(CUSTOMER)).map(UserAccount::toAuthenticatedUser);
        if (found.isEmpty()) {
            log.warn("[DEMO] No existe el usuario {} (app.users.test-users.enabled): no se crean órdenes", CUSTOMER);
            return;
        }
        AuthenticatedUser customer = found.get();
        if (hasOrders(customer)) {
            log.info("[DEMO] Las órdenes de ejemplo ya existen: no se crean otra vez");
            return;
        }
        Optional<CatalogProduct> laptop = product("SKU-LAPTOP");
        Optional<CatalogProduct> mouse = product("SKU-MOUSE");
        Optional<CatalogProduct> book = product("SKU-BOOK");
        if (laptop.isEmpty() || mouse.isEmpty() || book.isEmpty()) {
            log.warn("[DEMO] Faltan los productos de ejemplo (app.products.demo-data.enabled): no se crean órdenes");
            return;
        }

        OrderResponse confirmed = RunAs.user(
                customer,
                () -> orderService.createOrder(new CreateOrderRequest(List.of(
                        new OrderItemRequest(laptop.get().id(), 1),
                        new OrderItemRequest(mouse.get().id(), 2)))));
        RunAs.system(() -> orderService.confirmOrder(UUID.fromString(confirmed.id())));

        OrderResponse pending = RunAs.user(
                customer,
                () -> orderService.createOrder(new CreateOrderRequest(
                        List.of(new OrderItemRequest(book.get().id(), 1)))));

        log.info("[DEMO] Órdenes de ejemplo creadas: {} (CONFIRMED) y {} (PENDING)", confirmed.id(), pending.id());
    }

    private Optional<CatalogProduct> product(String sku) {
        return RunAs.system(() -> catalog.findAvailableBySku(sku));
    }

    private boolean hasOrders(AuthenticatedUser customer) {
        return RunAs.system(() -> orderService
                        .findOrders(null, customer.id(), PageQuery.of(0, 1))
                        .totalElements())
                > 0;
    }
}
