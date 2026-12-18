package com.example.app.notifications.client.http;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.app.notifications.config.NotificationProperties;
import com.example.app.notifications.exception.EmailDeliveryException;
import com.example.app.notifications.model.EmailMessage;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

/**
 * El client HTTP contra un servidor simulado (MockRestServiceServer): el JSON que se envía,
 * qué se reintenta y cómo se traducen los errores. Sin red y sin Spring.
 */
class HttpEmailClientTest {

    private static final String SEND = "http://mail.test/api/v1/send";
    private static final EmailMessage MESSAGE = new EmailMessage("ana@example.com", "Tu orden 1", "Hola");

    private MockRestServiceServer server;
    private HttpEmailClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        NotificationProperties properties = new NotificationProperties(new NotificationProperties.Email(
                true,
                URI.create("http://mail.test"),
                "tienda@example.com",
                "Tienda",
                new NotificationProperties.Retry(2, Duration.ofMillis(1), Duration.ofMillis(5))));
        client = new HttpEmailClient(builder, properties);
    }

    @Test
    @DisplayName("Envía el JSON que espera el proveedor (From, To, Subject, Text)")
    void sendsProviderJson() {
        server.expect(once(), requestTo(SEND))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        { "From": { "Email": "tienda@example.com", "Name": "Tienda" },
                          "To": [ { "Email": "ana@example.com" } ],
                          "Subject": "Tu orden 1",
                          "Text": "Hola" }
                        """))
                .andRespond(withSuccess("{ \"ID\": \"abc\" }", MediaType.APPLICATION_JSON));

        client.send(MESSAGE);

        server.verify();
    }

    @Test
    @DisplayName("Un error pasajero (503, 429, timeout) se reintenta y, si luego responde, el envío sale bien")
    void retriesTransientErrors() {
        server.expect(once(), requestTo(SEND)).andRespond(withServiceUnavailable());
        server.expect(once(), requestTo(SEND)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(once(), requestTo(SEND))
                .andRespond(withSuccess("{ \"ID\": \"abc\" }", MediaType.APPLICATION_JSON));

        client.send(MESSAGE);

        server.verify();
    }

    @Test
    @DisplayName("Si el proveedor sigue fallando, después de los reintentos → EmailDeliveryException con la causa")
    void givesUpAfterRetries() {
        server.expect(times(3), requestTo(SEND)).andRespond(withServerError()); // 1 intento + 2 reintentos

        assertThatThrownBy(() -> client.send(MESSAGE))
                .isInstanceOf(EmailDeliveryException.class)
                .hasCauseInstanceOf(HttpServerErrorException.class)
                .hasMessageContaining("Tu orden 1")
                .hasMessageNotContaining("ana@example.com");
        server.verify();
    }

    @Test
    @DisplayName("Un 400 no se reintenta: el proveedor dijo que el mensaje está mal")
    void doesNotRetryClientErrors() {
        server.expect(once(), requestTo(SEND)).andRespond(withBadRequest());

        assertThatThrownBy(() -> client.send(MESSAGE))
                .isInstanceOf(EmailDeliveryException.class)
                .hasCauseInstanceOf(HttpClientErrorException.class);
        server.verify();
    }

    @Test
    @DisplayName("Red caída o timeout también se reintenta")
    void retriesNetworkErrors() {
        server.expect(once(), requestTo(SEND)).andRespond(withException(new SocketTimeoutException("lento")));
        server.expect(once(), requestTo(SEND))
                .andRespond(withSuccess("{ \"ID\": \"abc\" }", MediaType.APPLICATION_JSON));

        client.send(MESSAGE);

        server.verify();
    }
}
