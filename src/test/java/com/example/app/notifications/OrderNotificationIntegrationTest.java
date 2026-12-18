package com.example.app.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.example.app.notifications.client.EmailClient;
import com.example.app.notifications.exception.EmailDeliveryException;
import com.example.app.notifications.model.EmailMessage;
import com.example.app.orders.api.OrderConfirmed;
import com.example.app.orders.dto.CreateOrderRequest;
import com.example.app.orders.dto.OrderItemRequest;
import com.example.app.orders.dto.OrderResponse;
import com.example.app.orders.service.OrderService;
import com.example.app.shared.model.Role;
import com.example.app.shared.security.AuthenticatedUser;
import com.example.app.shared.security.RunAs;
import com.example.app.support.IntegrationTest;
import com.example.app.support.TestJwt;
import com.example.app.support.TestProducts;
import com.example.app.support.TestUsers;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Eventos entre funcionalidades de punta a punta, con Spring Modulith y PostgreSQL de verdad:
 * OrderService publica → event_publication → OrderEventsListener (otro hilo,
 * después del commit) → NotificationService → UserDirectory → EmailClient.
 *
 * Solo el envío es un mock: es la frontera con el sistema externo. Cada test filtra por el id de
 * su orden, porque los eventos de otros tests pueden llegar al mismo mock en cualquier momento.
 */
@IntegrationTest
class OrderNotificationIntegrationTest {

    @MockitoBean
    private EmailClient emailClient;

    @Autowired
    private OrderService orderService;

    @Autowired
    private TestUsers users;

    @Autowired
    private TestProducts products;

    @Autowired
    private FailedEventPublications failedEvents;

    @Autowired
    private JdbcTemplate jdbc;

    /** Un cliente nuevo con ese email (o sin él). */
    private AuthenticatedUser customer(String email) {
        return users.create(TestJwt.newUsername("avisos"), email, Role.CUSTOMER);
    }

    private UUID newPendingOrder(AuthenticatedUser customer) {
        UUID keyboard = products.create("Teclado", "10.00");
        OrderResponse order = RunAs.user(
                customer,
                () -> orderService.createOrder(new CreateOrderRequest(List.of(new OrderItemRequest(keyboard, 2)))));
        return UUID.fromString(order.id());
    }

    private static EmailMessage aboutOrder(UUID orderId) {
        return argThat(message -> message != null && message.subject().contains(orderId.toString()));
    }

    /** Espera el email de esta orden y lo devuelve (los de otros tests pueden llegar al mismo mock). */
    private EmailMessage sentAbout(UUID orderId) {
        verify(emailClient, timeout(5_000)).send(aboutOrder(orderId));
        ArgumentCaptor<EmailMessage> sent = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailClient, atLeastOnce()).send(sent.capture());
        return sent.getAllValues().stream()
                .filter(message -> message.subject().contains(orderId.toString()))
                .findFirst()
                .orElseThrow();
    }

    /** Filas de event_publication de los eventos de esta orden (completadas se borran). */
    private Integer pendingPublications(UUID orderId) {
        return jdbc.queryForObject(
                "select count(*) from event_publication where serialized_event like ?",
                Integer.class,
                "%" + orderId + "%");
    }

    private String publicationStatus(UUID orderId) {
        List<String> statuses = jdbc.queryForList(
                "select status from event_publication where serialized_event like ?",
                String.class,
                "%" + orderId + "%");
        return statuses.isEmpty() ? null : statuses.getFirst();
    }

    @Test
    @DisplayName("Confirmar envía un email al cliente: después del commit, en otro hilo y sin transacción abierta")
    void confirmationEmail() {
        UUID id = newPendingOrder(customer("cliente@example.com"));
        AtomicReference<String> statusSeenByListener = new AtomicReference<>();
        AtomicReference<Thread> listenerThread = new AtomicReference<>();
        AtomicBoolean insideTransaction = new AtomicBoolean(true);
        willAnswer(call -> {
                    statusSeenByListener.set(
                            jdbc.queryForObject("select status from orders where id = ?", String.class, id));
                    insideTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
                    listenerThread.set(Thread.currentThread()); // el último: avisa que la respuesta terminó
                    return null;
                })
                .given(emailClient)
                .send(aboutOrder(id));

        RunAs.system(() -> orderService.confirmOrder(id));

        EmailMessage email = sentAbout(id);
        assertThat(email.to()).isEqualTo("cliente@example.com");
        assertThat(email.subject()).isEqualTo("Tu orden " + id + " fue confirmada");
        assertThat(email.text()).contains("Total: 20.00");
        // verify(timeout) vuelve en cuanto se registra la llamada, antes de que termine la respuesta
        await().atMost(Duration.ofSeconds(5)).until(() -> listenerThread.get() != null);
        assertThat(statusSeenByListener)
                .as("el listener ve la orden ya guardada")
                .hasValue("CONFIRMED");
        assertThat(listenerThread.get()).isNotSameAs(Thread.currentThread());
        assertThat(insideTransaction).as("¿envió con una transacción abierta?").isFalse();
        await().atMost(Duration.ofSeconds(5)).until(() -> pendingPublications(id) == 0); // completado y borrado
    }

    @Test
    @DisplayName("Cancelar envía el aviso de cancelación")
    void cancellationEmail() {
        AuthenticatedUser customer = customer("cancela@example.com");
        UUID id = newPendingOrder(customer);

        RunAs.user(customer, () -> orderService.cancelOrder(id));

        EmailMessage email = sentAbout(id);
        assertThat(email.subject()).isEqualTo("Tu orden " + id + " fue cancelada");
        assertThat(email.text()).contains("a petición tuya");
    }

    @Test
    @DisplayName("Un cliente sin email: no se envía nada y el evento se da por entregado")
    void customerWithoutEmail() {
        UUID id = newPendingOrder(customer(null));

        RunAs.system(() -> orderService.confirmOrder(id));

        await().atMost(Duration.ofSeconds(5)).until(() -> pendingPublications(id) == 0);
        verify(emailClient, never()).send(aboutOrder(id));
    }

    @Test
    @DisplayName("Si el email falla, la orden sigue CONFIRMED y el evento queda FAILED; al reintentarlo se entrega")
    void failedEmailIsKeptAndResubmitted() {
        UUID id = newPendingOrder(customer("caido@example.com"));
        willThrow(new EmailDeliveryException("Proveedor caído", null))
                .given(emailClient)
                .send(aboutOrder(id));

        OrderResponse confirmed = RunAs.system(() -> orderService.confirmOrder(id));

        assertThat(confirmed.status()).isEqualTo("CONFIRMED");
        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(publicationStatus(id)));
        assertThat(jdbc.queryForObject("select status from orders where id = ?", String.class, id))
                .isEqualTo("CONFIRMED");

        // El proveedor vuelve: lo que hace FailedEventResubmissionJob en cada pasada
        willDoNothing().given(emailClient).send(any());
        failedEvents.resubmit(ResubmissionOptions.defaults()
                .withMinAge(Duration.ZERO)
                .withFilter(publication -> publication.getEvent() instanceof OrderConfirmed event
                        && event.orderId().equals(id)));

        await().atMost(Duration.ofSeconds(5)).until(() -> pendingPublications(id) == 0);
        verify(emailClient, after(200).times(2)).send(aboutOrder(id));
    }

    @Test
    @DisplayName("Un error en una orden no frena el aviso de otra")
    void oneFailureDoesNotBlockOthers() {
        UUID failing = newPendingOrder(customer("uno@example.com"));
        UUID fine = newPendingOrder(customer("dos@example.com"));
        willThrow(new EmailDeliveryException("Rechazado", null))
                .given(emailClient)
                .send(aboutOrder(failing));

        RunAs.system(() -> orderService.confirmOrder(failing));
        RunAs.system(() -> orderService.confirmOrder(fine));

        verify(emailClient, timeout(5_000).times(1)).send(aboutOrder(fine));
        await().atMost(Duration.ofSeconds(5)).until(() -> pendingPublications(fine) == 0);
        verify(emailClient, timeout(5_000).times(1)).send(aboutOrder(failing)); // en otro hilo, en paralelo
    }
}
