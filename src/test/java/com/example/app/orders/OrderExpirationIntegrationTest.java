package com.example.app.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.example.app.notifications.client.EmailClient;
import com.example.app.orders.dto.CreateOrderRequest;
import com.example.app.orders.dto.OrderItemRequest;
import com.example.app.orders.service.OrderService;
import com.example.app.shared.model.Role;
import com.example.app.shared.security.AuthenticatedUser;
import com.example.app.shared.security.RunAs;
import com.example.app.support.IntegrationTest;
import com.example.app.support.TestJwt;
import com.example.app.support.TestProducts;
import com.example.app.support.TestUsers;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * La caducidad de punta a punta: OrderService.expirePendingOrders contra PostgreSQL, con el
 * evento y el email que produce. OrderExpirationJob está apagado en los tests
 * (IntegrationTest): aquí se llama al service como lo hace el job, con RunAs.system.
 *
 * La antigüedad de una orden se simula cambiando created_at con SQL: la base es la de
 * verdad y el TTL, el de application.yml (48 h).
 */
@IntegrationTest
class OrderExpirationIntegrationTest {

    /** El mismo mock que OrderNotificationIntegrationTest: así las dos clases comparten contexto. */
    @MockitoBean
    private EmailClient emailClient;

    @Autowired
    private OrderService orderService;

    @Autowired
    private TestUsers users;

    @Autowired
    private TestProducts products;

    @Autowired
    private JdbcTemplate jdbc;

    private AuthenticatedUser customer() {
        return users.create(TestJwt.newUsername("caduca"), "caduca@example.com", Role.CUSTOMER);
    }

    private UUID newPendingOrder(AuthenticatedUser customer) {
        UUID keyboard = products.create("Teclado", "10.00");
        return UUID.fromString(RunAs.user(
                        customer,
                        () -> orderService.createOrder(
                                new CreateOrderRequest(List.of(new OrderItemRequest(keyboard, 1)))))
                .id());
    }

    private void createdDaysAgo(UUID orderId, int days) {
        jdbc.update("update orders set created_at = now() - make_interval(days => ?) where id = ?", days, orderId);
    }

    private String status(UUID orderId) {
        return jdbc.queryForObject("select status from orders where id = ?", String.class, orderId);
    }

    @Test
    @DisplayName("Solo caduca lo PENDING más viejo que el TTL: se cancela y el cliente recibe el aviso")
    void expiresOnlyOverduePendingOrders() {
        AuthenticatedUser customer = customer();
        UUID overdue = newPendingOrder(customer);
        UUID recent = newPendingOrder(customer);
        UUID confirmed = newPendingOrder(customer);
        RunAs.system(() -> orderService.confirmOrder(confirmed));
        createdDaysAgo(overdue, 3);
        createdDaysAgo(confirmed, 3);

        int expired = RunAs.system(orderService::expirePendingOrders);

        assertThat(expired).isPositive();
        assertThat(status(overdue)).isEqualTo("CANCELLED");
        assertThat(status(recent)).isEqualTo("PENDING");
        assertThat(status(confirmed)).isEqualTo("CONFIRMED");
        assertThat(jdbc.queryForObject("select updated_by from orders where id = ?", String.class, overdue))
                .as("lo hizo la aplicación")
                .isEqualTo("system");
        verify(emailClient, timeout(5_000))
                .send(argThat(message -> message.subject().contains(overdue.toString())
                        && message.text().contains("no se confirmó a tiempo")));
    }

    @Test
    @DisplayName("Una segunda pasada no vuelve a tocar lo que ya caducó")
    void idempotent() {
        UUID overdue = newPendingOrder(customer());
        createdDaysAgo(overdue, 3);
        RunAs.system(orderService::expirePendingOrders);

        RunAs.system(orderService::expirePendingOrders);

        assertThat(status(overdue)).isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject("select version from orders where id = ?", Long.class, overdue))
                .isEqualTo(1L);
    }

    @Test
    @DisplayName("Caducar órdenes es solo de la aplicación (ADMIN): un CUSTOMER recibe AccessDenied")
    void onlyAdmin() {
        AuthenticatedUser customer = customer();

        assertThatThrownBy(() -> RunAs.user(customer, orderService::expirePendingOrders))
                .isInstanceOf(AccessDeniedException.class);
    }
}
