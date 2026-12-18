package com.example.app.notifications.client.http;

import com.example.app.notifications.client.EmailClient;
import com.example.app.notifications.config.NotificationProperties;
import com.example.app.notifications.exception.EmailDeliveryException;
import com.example.app.notifications.model.EmailMessage;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

/**
 * Capa: client.http. Envía el email por el API HTTP del proveedor (EmailApi).
 *
 * Es el modelo para cualquier integración HTTP:
 *   - Configuración tipada y validada (NotificationProperties): la URL y el remitente
 *     llegan por variables de entorno (APP_NOTIFICATIONS_EMAIL_BASE_URL...).
 *   - Timeouts siempre: los pone spring.http.clients.* en application.yml
 *     para todos los clientes HTTP. Sin ellos, un proveedor colgado bloquea el hilo para siempre.
 *   - Reintentos solo de lo que puede salir bien al repetir (red, timeout, 5xx, 429), con
 *     espera creciente (RetryTemplate de Spring Framework 7). Un 400 no se reintenta: el
 *     proveedor dijo que el mensaje está mal.
 *   - Errores traducidos: fuera de este paquete solo se conoce
 *     EmailDeliveryException, como repository.jpa traduce las de la base de datos.
 *   - Sin datos personales en los logs: se registra el asunto, nunca el destinatario.
 *
 * Los reintentos de aquí cubren cortes de segundos. Si el proveedor sigue caído, la excepción sube,
 * el evento queda FAILED y FailedEventResubmissionJob lo vuelve a intentar minutos después
 * (ADR 0007).
 */
@Component
@ConditionalOnBooleanProperty("app.notifications.email.enabled")
public class HttpEmailClient implements EmailClient {

    private static final Logger log = LoggerFactory.getLogger(HttpEmailClient.class);

    private final EmailApi api;
    private final EmailApi.Address from;
    private final RetryTemplate retryTemplate;

    /**
     * restClientBuilder: el de Spring Boot (uno nuevo por inyección): ya trae los timeouts, la
     *   conversión JSON y las métricas de cada llamada
     */
    public HttpEmailClient(RestClient.Builder restClientBuilder, NotificationProperties properties) {
        NotificationProperties.Email email = properties.email();
        RestClient restClient =
                restClientBuilder.baseUrl(email.baseUrl().toString()).build();
        this.api = HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient))
                .build()
                .createClient(EmailApi.class);
        this.from = new EmailApi.Address(email.from(), email.fromName());
        NotificationProperties.Retry retry = email.retry();
        this.retryTemplate = new RetryTemplate(RetryPolicy.builder()
                .maxRetries(retry.maxRetries())
                .delay(retry.delay())
                .multiplier(2)
                .maxDelay(retry.maxDelay())
                .predicate(HttpEmailClient::isTransient)
                .build());
    }

    @Override
    public void send(EmailMessage message) {
        EmailApi.SendRequest request = new EmailApi.SendRequest(
                from, List.of(new EmailApi.Address(message.to(), null)), message.subject(), message.text());
        try {
            EmailApi.SendResponse response = retryTemplate.execute(() -> api.send(request));
            log.info("Email \"{}\" enviado (id del proveedor: {})", message.subject(), response.id());
        } catch (RetryException e) {
            throw new EmailDeliveryException(
                    "El proveedor de email no aceptó \"%s\" (%d reintentos): %s"
                            .formatted(message.subject(), e.getRetryCount(), e.getCause()),
                    e.getCause());
        }
    }

    /** ¿Puede salir bien si se repite? Red caída o timeout, error del proveedor (5xx) o "demasiadas peticiones" (429). */
    private static boolean isTransient(Throwable e) {
        return e instanceof ResourceAccessException
                || e instanceof HttpServerErrorException
                || e instanceof HttpClientErrorException.TooManyRequests;
    }
}
