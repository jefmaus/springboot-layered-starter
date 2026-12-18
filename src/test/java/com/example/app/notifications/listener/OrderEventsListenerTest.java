package com.example.app.notifications.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willAnswer;

import com.example.app.notifications.service.NotificationService;
import com.example.app.orders.api.OrderCancelled;
import com.example.app.orders.api.OrderConfirmed;
import com.example.app.shared.model.Money;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** El listener no tiene reglas: llama al service como la aplicación, porque en su hilo no hay usuario. */
@ExtendWith(MockitoExtension.class)
class OrderEventsListenerTest {

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private OrderEventsListener listener;

    @Test
    @DisplayName("Cada evento llega al service con el usuario system en el contexto, y el contexto se limpia después")
    void callsServiceAsSystem() {
        AtomicReference<Authentication> seen = new AtomicReference<>();
        willAnswer(call -> {
                    seen.set(SecurityContextHolder.getContext().getAuthentication());
                    return null;
                })
                .given(notificationService)
                .notifyOrderConfirmed(any());
        willAnswer(call -> null).given(notificationService).notifyOrderCancelled(any());

        UUID customer = UUID.randomUUID();
        listener.on(new OrderConfirmed(UUID.randomUUID(), customer, Money.of("1"), Instant.now()));
        listener.on(new OrderCancelled(UUID.randomUUID(), customer, OrderCancelled.Reason.REQUESTED, Instant.now()));

        assertThat(seen.get().getName()).isEqualTo("system");
        assertThat(seen.get().getAuthorities()).extracting(Object::toString).contains("ROLE_ADMIN");
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
