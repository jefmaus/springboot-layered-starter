package com.example.app.notifications.client.log;

import com.example.app.notifications.client.EmailClient;
import com.example.app.notifications.model.EmailMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

/**
 * Capa: client.log. El EmailClient cuando no hay proveedor configurado
 * (app.notifications.email.enabled=false, el valor por defecto): no envía nada, lo deja en
 * el log. El destinatario no se escribe (dato personal).
 */
@Component
@ConditionalOnBooleanProperty(name = "app.notifications.email.enabled", havingValue = false, matchIfMissing = true)
public class LoggingEmailClient implements EmailClient {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailClient.class);

    @Override
    public void send(EmailMessage message) {
        log.info("[EMAIL desactivado] No se envía \"{}\" (app.notifications.email.enabled=false)", message.subject());
    }
}
