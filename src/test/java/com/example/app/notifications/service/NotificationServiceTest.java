package com.example.app.notifications.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.app.notifications.client.EmailClient;
import com.example.app.notifications.exception.EmailDeliveryException;
import com.example.app.notifications.model.EmailMessage;
import com.example.app.orders.api.OrderCancelled;
import com.example.app.orders.api.OrderConfirmed;
import com.example.app.shared.model.Money;
import com.example.app.users.api.UserContact;
import com.example.app.users.api.UserDirectory;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final UUID ORDER = UUID.fromString("66666666-6666-6666-6666-666666666666");
    private static final UUID CUSTOMER = UUID.fromString("77777777-7777-7777-7777-777777777777");
    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Mock
    private UserDirectory userDirectory;

    @Mock
    private EmailClient emailClient;

    @InjectMocks
    private NotificationService service;

    private EmailMessage sent() {
        ArgumentCaptor<EmailMessage> message = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailClient).send(message.capture());
        return message.getValue();
    }

    @Test
    @DisplayName("Orden confirmada: busca el email del cliente y le envía el total")
    void confirmed() {
        given(userDirectory.findContact(CUSTOMER))
                .willReturn(Optional.of(new UserContact(CUSTOMER, "ana@example.com")));

        service.notifyOrderConfirmed(new OrderConfirmed(ORDER, CUSTOMER, Money.of("1348.90"), NOW));

        EmailMessage message = sent();
        assertThat(message.to()).isEqualTo("ana@example.com");
        assertThat(message.subject()).isEqualTo("Tu orden " + ORDER + " fue confirmada");
        assertThat(message.text()).contains("Total: 1348.90");
    }

    @Test
    @DisplayName("Orden cancelada: el texto dice por qué (a petición o por caducidad)")
    void cancelled() {
        given(userDirectory.findContact(CUSTOMER))
                .willReturn(Optional.of(new UserContact(CUSTOMER, "ana@example.com")));

        service.notifyOrderCancelled(new OrderCancelled(ORDER, CUSTOMER, OrderCancelled.Reason.EXPIRED, NOW));

        assertThat(sent().text()).contains("no se confirmó a tiempo");
    }

    @Test
    @DisplayName("Si el cliente no tiene email (o ya no existe), no se envía nada")
    void noContact() {
        given(userDirectory.findContact(CUSTOMER)).willReturn(Optional.empty());

        service.notifyOrderConfirmed(new OrderConfirmed(ORDER, CUSTOMER, Money.of("1"), NOW));
        service.notifyOrderCancelled(new OrderCancelled(ORDER, CUSTOMER, OrderCancelled.Reason.REQUESTED, NOW));

        verifyNoInteractions(emailClient);
    }

    @Test
    @DisplayName("Si el proveedor falla, la excepción sube: así el evento queda FAILED y se reintenta")
    void deliveryFailurePropagates() {
        given(userDirectory.findContact(CUSTOMER))
                .willReturn(Optional.of(new UserContact(CUSTOMER, "ana@example.com")));
        willThrow(new EmailDeliveryException("caído", null)).given(emailClient).send(any());

        assertThatThrownBy(() -> service.notifyOrderConfirmed(new OrderConfirmed(ORDER, CUSTOMER, Money.of("1"), NOW)))
                .isInstanceOf(EmailDeliveryException.class);
    }
}
