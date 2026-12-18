package com.example.app.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.orders.dto.CreateOrderRequest;
import com.example.app.orders.dto.OrderItemRequest;
import com.example.app.orders.model.Order;
import com.example.app.orders.model.OrderId;
import com.example.app.orders.repository.OrderRepository;
import com.example.app.orders.service.OrderService;
import com.example.app.shared.exception.ConcurrentUpdateException;
import com.example.app.shared.model.Role;
import com.example.app.shared.security.AuthenticatedUser;
import com.example.app.shared.security.RunAs;
import com.example.app.support.IntegrationTest;
import com.example.app.support.TestProducts;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Dos peticiones cambian la misma orden a la vez: el problema que resuelve @Version.
 *
 *   Petición B: lee la orden (PENDING, versión 0) y decide cancelarla
 *   Petición A: confirma la misma orden y hace commit         → la fila pasa a versión 1
 *   Petición B: guarda con la versión 0 que leyó              → UPDATE ... WHERE version = 0
 *                                                               no encuentra la fila → choque
 *
 * Sin @Version, B guardaría CANCELLED encima de la confirmación de A sin que nadie se
 * enterara. Con @Version, B falla, su transacción hace rollback y la API responde 409.
 *
 * Se llama al service directamente, sin HTTP, así que se indica en nombre de quién
 * (RunAs). El contexto de seguridad no viaja a otro hilo: el CompletableFuture vuelve
 * a usar RunAs.
 */
@IntegrationTest
class ConcurrentUpdateIntegrationTest {

    private static final AuthenticatedUser CUSTOMER =
            new AuthenticatedUser(UUID.randomUUID(), "test|concurrente", Set.of(Role.CUSTOMER));

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private TestProducts products;

    @Test
    @DisplayName("Dos peticiones a la vez: la segunda en guardar choca y no pisa a la primera")
    void secondWriterLoses() {
        UUID id = UUID.fromString(RunAs.user(
                        CUSTOMER,
                        () -> orderService.createOrder(new CreateOrderRequest(
                                List.of(new OrderItemRequest(products.create("Teclado", "10.00"), 1)))))
                .id());

        // La petición B hace los mismos pasos que OrderService.cancelOrder, pero aquí podemos
        // meter a la petición A justo entre "leer" y "guardar".
        assertThatThrownBy(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    Order b = orderRepository.findById(new OrderId(id)).orElseThrow(); // B lee: PENDING, v0
                    b.cancel(); // B decide cancelar

                    CompletableFuture.runAsync(() -> RunAs.system(() -> orderService.confirmOrder(id)))
                            .join(); // A confirma y hace commit: v1

                    orderRepository.save(b); // B guarda con v0
                }))
                .isInstanceOf(ConcurrentUpdateException.class);

        // La confirmación de A sobrevive: B no la pisó.
        assertThat(RunAs.system(() -> orderService.getOrder(id)).status()).isEqualTo("CONFIRMED");
    }
}
